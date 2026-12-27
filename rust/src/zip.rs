//! Reads ZIP/CBZ/EPUB files straight from the central directory, so page 200
//! opens as fast as page 1. Anything unusual returns `None`, and the app then
//! uses libarchive instead.

use std::collections::HashMap;
use std::io::{self, Read};

use flate2::read::DeflateDecoder;

const EOCD_LEN: usize = 22;
const MAX_COMMENT: usize = 0xFFFF;
const MAX_ENTRIES: u64 = 1_000_000;

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Entry {
    pub name: String,
    pub is_file: bool,
    pub size: u64,
    compressed: u64,
    offset: u64,
    method: u16,
    flags: u16,
    crc: u32,
}

pub struct Archive<'a> {
    data: &'a [u8],
    entries: Vec<Entry>,
    by_name: HashMap<String, usize>,
}

fn u16_at(d: &[u8], at: usize) -> Option<u16> {
    Some(u16::from_le_bytes(d.get(at..at.checked_add(2)?)?.try_into().ok()?))
}

fn u32_at(d: &[u8], at: usize) -> Option<u32> {
    Some(u32::from_le_bytes(d.get(at..at.checked_add(4)?)?.try_into().ok()?))
}

fn u64_at(d: &[u8], at: usize) -> Option<u64> {
    Some(u64::from_le_bytes(d.get(at..at.checked_add(8)?)?.try_into().ok()?))
}

fn find_eocd(d: &[u8]) -> Option<usize> {
    let last = d.len().checked_sub(EOCD_LEN)?;
    let first = last.saturating_sub(MAX_COMMENT);
    (first..=last).rev().find(|&at| {
        d[at..].starts_with(b"PK\x05\x06")
            && u16_at(d, at + 20).is_some_and(|len| at + EOCD_LEN + len as usize <= d.len())
    })
}

/// Returns the end of the central directory, its size, its offset and the entry count.
fn directory(d: &[u8], eocd: usize) -> Option<(usize, u64, u64, u64)> {
    let count = u16_at(d, eocd + 10)?;
    let size = u32_at(d, eocd + 12)?;
    let offset = u32_at(d, eocd + 16)?;
    if u16_at(d, eocd + 4)? != u16_at(d, eocd + 6)? {
        return None; // split over several files
    }
    if count != u16::MAX && size != u32::MAX && offset != u32::MAX {
        return Some((eocd, size.into(), offset.into(), count.into()));
    }
    let locator = eocd.checked_sub(20)?;
    if !d[locator..].starts_with(b"PK\x06\x07") {
        return Some((eocd, size.into(), offset.into(), count.into()));
    }
    let end64 = usize::try_from(u64_at(d, locator + 8)?).ok()?;
    if !d.get(end64..)?.starts_with(b"PK\x06\x06") {
        return None;
    }
    Some((end64, u64_at(d, end64 + 40)?, u64_at(d, end64 + 48)?, u64_at(d, end64 + 32)?))
}

impl<'a> Archive<'a> {
    pub fn open(data: &'a [u8]) -> Option<Self> {
        // A ZIP that starts with other data (self-extracting) goes to libarchive.
        if !(data.starts_with(b"PK\x03\x04") || data.starts_with(b"PK\x05\x06")) {
            return None;
        }
        let eocd = find_eocd(data)?;
        let (end, size, offset, count) = directory(data, eocd)?;
        if count > MAX_ENTRIES || offset.checked_add(size)? != end as u64 {
            return None;
        }

        let mut at = usize::try_from(offset).ok()?;
        let mut entries = Vec::with_capacity((count as usize).min(data.len() / 46));
        for _ in 0..count {
            let (entry, next) = read_header(data, at)?;
            entries.push(entry);
            at = next;
        }
        // libarchive lists entries in file order.
        entries.sort_by_key(|e| e.offset);
        let mut by_name = HashMap::with_capacity(entries.len());
        for (i, e) in entries.iter().enumerate() {
            by_name.entry(e.name.clone()).or_insert(i);
        }
        Some(Self { data, entries, by_name })
    }

    pub fn entries(&self) -> &[Entry] {
        &self.entries
    }

    pub fn find(&self, name: &str) -> Option<usize> {
        self.by_name.get(name).copied()
    }

    /// Opens one entry. `None` means: not readable here, let libarchive try.
    pub fn stream(&self, index: usize) -> Option<EntryStream<'a>> {
        let e = self.entries.get(index)?;
        // Bit 0: encrypted. Bit 6: strong encryption. Bit 13: masked headers.
        if e.flags & 0b0010_0000_0100_0001 != 0 {
            return None;
        }
        let at = usize::try_from(e.offset).ok()?;
        if !self.data.get(at..)?.starts_with(b"PK\x03\x04") {
            return None;
        }
        let name = u16_at(self.data, at + 26)? as usize;
        let extra = u16_at(self.data, at + 28)? as usize;
        let start = at + 30 + name + extra;
        let len = usize::try_from(e.compressed).ok()?;
        let raw = self.data.get(start..start.checked_add(len)?)?;
        let body = match e.method {
            0 if e.compressed == e.size => Body::Stored(raw),
            8 => Body::Deflate(Box::new(DeflateDecoder::new(raw))),
            _ => return None,
        };
        Some(EntryStream { body, left: e.size, crc: crc32fast::Hasher::new(), expected: e.crc })
    }
}

fn read_header(d: &[u8], at: usize) -> Option<(Entry, usize)> {
    if !d.get(at..)?.starts_with(b"PK\x01\x02") {
        return None;
    }
    let made_by = d.get(at + 5).copied()?;
    let flags = u16_at(d, at + 8)?;
    let method = u16_at(d, at + 10)?;
    let crc = u32_at(d, at + 16)?;
    let mut compressed = u64::from(u32_at(d, at + 20)?);
    let mut size = u64::from(u32_at(d, at + 24)?);
    let name_len = u16_at(d, at + 28)? as usize;
    let extra_len = u16_at(d, at + 30)? as usize;
    let comment_len = u16_at(d, at + 32)? as usize;
    let attributes = u32_at(d, at + 38)?;
    let mut offset = u64::from(u32_at(d, at + 42)?);

    let name_end = at + 46 + name_len;
    let name = std::str::from_utf8(d.get(at + 46..name_end)?).ok()?;
    // Old Windows tools: libarchive has special rules for these names.
    if name.contains('\\') || name.contains('\0') {
        return None;
    }
    let extra = d.get(name_end..name_end + extra_len)?;

    let max = u64::from(u32::MAX);
    if size == max || compressed == max || offset == max {
        let field = zip64_field(extra)?;
        let mut pos = 0;
        for value in [&mut size, &mut compressed, &mut offset] {
            if *value == max {
                *value = u64_at(field, pos)?;
                pos += 8;
            }
        }
    }

    // Files made on Unix keep their type (link, folder) in the upper half.
    let kind = if made_by == 3 { (attributes >> 16) & 0o170000 } else { 0 };
    let is_file = !name.ends_with('/') && (kind == 0 || kind == 0o100000);
    let entry = Entry { name: name.to_owned(), is_file, size, compressed, offset, method, flags, crc };
    Some((entry, name_end + extra_len + comment_len))
}

fn zip64_field(mut extra: &[u8]) -> Option<&[u8]> {
    while extra.len() >= 4 {
        let len = u16_at(extra, 2)? as usize;
        let body = extra.get(4..4 + len)?;
        if u16_at(extra, 0)? == 1 {
            return Some(body);
        }
        extra = &extra[4 + len..];
    }
    None
}

enum Body<'a> {
    Stored(&'a [u8]),
    Deflate(Box<DeflateDecoder<&'a [u8]>>),
}

pub struct EntryStream<'a> {
    body: Body<'a>,
    left: u64,
    crc: crc32fast::Hasher,
    expected: u32,
}

fn bad(message: &str) -> io::Error {
    io::Error::new(io::ErrorKind::InvalidData, message)
}

impl Read for EntryStream<'_> {
    fn read(&mut self, buf: &mut [u8]) -> io::Result<usize> {
        // Never hand out more than the declared size (zip bomb guard).
        let want = buf.len().min(usize::try_from(self.left).unwrap_or(usize::MAX));
        if want == 0 {
            return Ok(0);
        }
        let n = match &mut self.body {
            Body::Stored(raw) => raw.read(&mut buf[..want])?,
            Body::Deflate(inflate) => inflate.read(&mut buf[..want])?,
        };
        if n == 0 {
            return Err(bad("archive entry ends too early"));
        }
        self.crc.update(&buf[..n]);
        self.left -= n as u64;
        if self.left == 0 && self.crc.clone().finalize() != self.expected {
            return Err(bad("archive entry is damaged"));
        }
        Ok(n)
    }
}
