use std::io::{Read, Write};
use std::process::Command;

use flate2::{write::DeflateEncoder, Compression};
use kacacore::zip::Archive;

/// Small ZIP writer, only for these tests.
fn build(files: &[(&str, &[u8], bool)]) -> Vec<u8> {
    let (mut out, mut dir) = (Vec::new(), Vec::new());
    for (name, data, deflate) in files {
        let packed = if *deflate {
            let mut e = DeflateEncoder::new(Vec::new(), Compression::default());
            e.write_all(data).unwrap();
            e.finish().unwrap()
        } else {
            data.to_vec()
        };
        let offset = out.len() as u32;
        let mut common = Vec::new();
        common.extend(20u16.to_le_bytes());
        common.extend(0x0800u16.to_le_bytes());
        common.extend((if *deflate { 8u16 } else { 0 }).to_le_bytes());
        common.extend([0; 4]);
        common.extend(crc32fast::hash(data).to_le_bytes());
        common.extend((packed.len() as u32).to_le_bytes());
        common.extend((data.len() as u32).to_le_bytes());
        common.extend((name.len() as u16).to_le_bytes());
        common.extend(0u16.to_le_bytes());
        out.extend(b"PK\x03\x04");
        out.extend(&common);
        out.extend(name.as_bytes());
        out.extend(packed);
        dir.extend(b"PK\x01\x02\x14\x00");
        dir.extend(&common);
        dir.extend([0; 10]);
        dir.extend(offset.to_le_bytes());
        dir.extend(name.as_bytes());
    }
    let at = out.len() as u32;
    let size = dir.len() as u32;
    out.extend(dir);
    out.extend(b"PK\x05\x06\0\0\0\0");
    out.extend((files.len() as u16).to_le_bytes());
    out.extend((files.len() as u16).to_le_bytes());
    out.extend(size.to_le_bytes());
    out.extend(at.to_le_bytes());
    out.extend([0; 2]);
    out
}

fn read(a: &Archive, name: &str) -> std::io::Result<Vec<u8>> {
    let mut out = Vec::new();
    a.stream(a.find(name).unwrap()).unwrap().read_to_end(&mut out)?;
    Ok(out)
}

#[test]
fn reads_stored_and_packed_entries() {
    let big: Vec<u8> = (0..300_000u32).map(|i| (i * 7 % 251) as u8).collect();
    let z = build(&[("bab 1/", b"", false), ("bab 1/01.jpg", &big, true), ("漫画.png", b"abc", false), ("kosong", b"", true)]);
    let a = Archive::open(&z).unwrap();
    assert_eq!(a.entries().len(), 4);
    assert!(!a.entries()[0].is_file);
    assert!(a.entries()[1].is_file);
    assert_eq!(read(&a, "bab 1/01.jpg").unwrap(), big);
    assert_eq!(read(&a, "漫画.png").unwrap(), b"abc");
    assert_eq!(read(&a, "kosong").unwrap(), b"");
    assert_eq!(a.find("tidak ada"), None);
}

#[test]
fn first_duplicate_wins() {
    let z = build(&[("a", b"satu", false), ("a", b"dua", false)]);
    assert_eq!(read(&Archive::open(&z).unwrap(), "a").unwrap(), b"satu");
}

#[test]
fn reports_damage_and_leaves_odd_files_to_libarchive() {
    let mut z = build(&[("a", b"isi halaman", false)]);
    z[33] ^= 1;
    assert!(read(&Archive::open(&z).unwrap(), "a").is_err());

    assert!(Archive::open(b"Rar!\x1a\x07\x00").is_none());
    assert!(Archive::open(b"").is_none());
    assert!(Archive::open(&build(&[("a\\b", b"x", false)])).is_none());

    let mut locked = build(&[("a", b"x", false)]);
    let dir = locked.windows(4).position(|w| w == b"PK\x01\x02").unwrap();
    locked[dir + 8] |= 1;
    let a = Archive::open(&locked).unwrap();
    assert!(a.stream(0).is_none());
}

/// Every cut and every flipped byte must give an error or data, never a crash.
#[test]
fn survives_broken_files() {
    let z = build(&[("a.jpg", &[9; 500], true), ("b.jpg", b"bbbb", false)]);
    let try_all = |d: &[u8]| {
        if let Some(a) = Archive::open(d) {
            for i in 0..a.entries().len() {
                if let Some(mut s) = a.stream(i) {
                    let _ = s.read_to_end(&mut Vec::new());
                }
            }
        }
    };
    for cut in 0..z.len() {
        try_all(&z[..cut]);
    }
    for at in 0..z.len() {
        for value in [0, 1, 0x7F, 0xFF] {
            let mut d = z.clone();
            d[at] = value;
            try_all(&d);
        }
    }
}

/// Checks against files made by another program (Python's zipfile).
#[test]
fn reads_zip_made_by_python() {
    let path = std::env::temp_dir().join(format!("kacacore-{}.zip", std::process::id()));
    let script = "import sys,zipfile\n\
        z=zipfile.ZipFile(sys.argv[1],'w',zipfile.ZIP_DEFLATED)\n\
        [z.writestr(f'{i:03}.txt',str(i)*5000) for i in range(200)]\n\
        z.open('zip64.bin','w',force_zip64=True).write(b'q'*70000)\n\
        z.comment=b'komentar'\nz.close()";
    let ok = Command::new("python").args(["-I", "-c", script]).arg(&path).status();
    if !ok.is_ok_and(|s| s.success()) {
        panic!("python is needed for this test");
    }
    let z = std::fs::read(&path).unwrap();
    std::fs::remove_file(&path).unwrap();
    let a = Archive::open(&z).unwrap();
    assert_eq!(a.entries().len(), 201);
    assert_eq!(read(&a, "199.txt").unwrap(), "199".repeat(5000).as_bytes());
    assert_eq!(read(&a, "zip64.bin").unwrap(), vec![b'q'; 70000]);
}
