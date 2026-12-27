//! Page edits for the reader: cut a double page, stack its halves, rotate it.
//! The result is a fast lossless PNG, so the page keeps its original sharpness.
//! `None` means: let the Android code do it.

use std::io::Cursor;

use image::codecs::png::{CompressionType, FilterType, PngEncoder};
use image::{
    DynamicImage, GenericImage, GenericImageView, ImageBuffer, ImageDecoder, ImageEncoder,
    ImageFormat, ImageReader, Limits, Pixel,
};

const MAX_MEMORY: u64 = 256 * 1024 * 1024;

#[derive(Clone, Copy, PartialEq, Eq, Debug)]
pub enum Side {
    Left,
    Right,
}

struct Page {
    image: DynamicImage,
    icc: Option<Vec<u8>>,
}

/// Number of colour channels in a JPEG, read from its frame header.
fn jpeg_channels(d: &[u8]) -> Option<u8> {
    let mut at = 2;
    loop {
        while *d.get(at)? == 0xFF && *d.get(at + 1)? == 0xFF {
            at += 1;
        }
        if *d.get(at)? != 0xFF {
            return None;
        }
        let marker = *d.get(at + 1)?;
        let len = u16::from_be_bytes([*d.get(at + 2)?, *d.get(at + 3)?]) as usize;
        if matches!(marker, 0xC0..=0xCF) && !matches!(marker, 0xC4 | 0xC8 | 0xCC) {
            return d.get(at + 9).copied();
        }
        at += 2 + len;
    }
}

fn decode(bytes: &[u8]) -> Option<Page> {
    let mut reader = ImageReader::new(Cursor::new(bytes)).with_guessed_format().ok()?;
    match reader.format()? {
        // Print colours (CMYK) need Android's own conversion.
        ImageFormat::Jpeg if !matches!(jpeg_channels(bytes), Some(1 | 3)) => return None,
        ImageFormat::Jpeg | ImageFormat::Png | ImageFormat::WebP => {}
        _ => return None,
    }
    let mut limits = Limits::default();
    limits.max_alloc = Some(MAX_MEMORY);
    reader.limits(limits);
    let mut decoder = reader.into_decoder().ok()?;
    let icc = decoder.icc_profile().ok().flatten();
    let image = match DynamicImage::from_decoder(decoder).ok()? {
        i @ (DynamicImage::ImageLuma8(_)
        | DynamicImage::ImageLumaA8(_)
        | DynamicImage::ImageRgb8(_)
        | DynamicImage::ImageRgba8(_)) => i,
        i @ DynamicImage::ImageLuma16(_) => i.into_luma8().into(),
        i @ DynamicImage::ImageLumaA16(_) => i.into_luma_alpha8().into(),
        i @ DynamicImage::ImageRgb16(_) => i.into_rgb8().into(),
        i => i.into_rgba8().into(),
    };
    Some(Page { image, icc })
}

fn encode(image: &DynamicImage, icc: Option<Vec<u8>>) -> Option<Vec<u8>> {
    let mut out = Vec::with_capacity(image.as_bytes().len() / 2);
    let mut encoder = PngEncoder::new_with_quality(&mut out, CompressionType::Fast, FilterType::Adaptive);
    if let Some(icc) = icc {
        encoder.set_icc_profile(icc).ok()?;
    }
    encoder
        .write_image(image.as_bytes(), image.width(), image.height(), image.color().into())
        .ok()?;
    Some(out)
}

fn half_start(width: u32, side: Side) -> u32 {
    match side {
        Side::Left => 0,
        Side::Right => width - width / 2,
    }
}

pub fn split_in_half(bytes: &[u8], side: Side) -> Option<Vec<u8>> {
    let Page { image, icc } = decode(bytes)?;
    let (w, h) = image.dimensions();
    if w < 2 {
        return None;
    }
    encode(&image.crop_imm(half_start(w, side), 0, w / 2, h), icc)
}

/// Puts both halves of a double page under each other, `upper` first.
pub fn split_and_merge(bytes: &[u8], upper: Side) -> Option<Vec<u8>> {
    let Page { image, icc } = decode(bytes)?;
    if image.width() < 2 {
        return None;
    }
    let stacked: DynamicImage = match &image {
        DynamicImage::ImageLuma8(i) => stack(i, upper)?.into(),
        DynamicImage::ImageLumaA8(i) => stack(i, upper)?.into(),
        DynamicImage::ImageRgb8(i) => stack(i, upper)?.into(),
        DynamicImage::ImageRgba8(i) => stack(i, upper)?.into(),
        _ => return None,
    };
    drop(image);
    encode(&stacked, icc)
}

fn stack<P: Pixel<Subpixel = u8> + 'static>(
    page: &ImageBuffer<P, Vec<u8>>,
    upper: Side,
) -> Option<ImageBuffer<P, Vec<u8>>> {
    let (w, h) = page.dimensions();
    let lower = if upper == Side::Left { Side::Right } else { Side::Left };
    let mut out = ImageBuffer::new(w / 2, h.checked_mul(2)?);
    out.copy_from(&*page.view(half_start(w, upper), 0, w / 2, h), 0, 0).ok()?;
    out.copy_from(&*page.view(half_start(w, lower), 0, w / 2, h), 0, h).ok()?;
    Some(out)
}

/// Clockwise, in steps of 90 degrees.
pub fn rotate(bytes: &[u8], degrees: i32) -> Option<Vec<u8>> {
    if degrees % 90 != 0 {
        return None;
    }
    let Page { image, icc } = decode(bytes)?;
    let image = match degrees.rem_euclid(360) {
        90 => image.rotate90(),
        180 => image.rotate180(),
        270 => image.rotate270(),
        _ => image,
    };
    encode(&image, icc)
}
