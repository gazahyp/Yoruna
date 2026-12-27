use std::io::Cursor;

use image::{DynamicImage, GrayImage, ImageFormat, Luma, Rgb, RgbImage};
use kacacore::pages::{rotate, split_and_merge, split_in_half, Side};

const RED: Rgb<u8> = Rgb([255, 0, 0]);
const BLUE: Rgb<u8> = Rgb([0, 0, 255]);

/// Red left half, blue right half, green dot in the top-left corner.
fn spread(w: u32, h: u32) -> RgbImage {
    let mut i = RgbImage::from_fn(w, h, |x, _| if x < w / 2 { RED } else { BLUE });
    i.put_pixel(0, 0, Rgb([0, 255, 0]));
    i
}

fn bytes(i: impl Into<DynamicImage>, f: ImageFormat) -> Vec<u8> {
    let mut out = Cursor::new(Vec::new());
    i.into().write_to(&mut out, f).unwrap();
    out.into_inner()
}

fn open(b: Vec<u8>) -> DynamicImage {
    image::load_from_memory(&b).unwrap()
}

#[test]
fn splits_even_and_odd_widths() {
    for f in [ImageFormat::Png, ImageFormat::WebP] {
        let page = bytes(spread(8, 4), f);
        let left = open(split_in_half(&page, Side::Left).unwrap()).into_rgb8();
        let right = open(split_in_half(&page, Side::Right).unwrap()).into_rgb8();
        assert_eq!(left.dimensions(), (4, 4));
        assert_eq!(*left.get_pixel(3, 3), RED);
        assert_eq!(*right.get_pixel(0, 0), BLUE);
    }
    let odd = open(split_in_half(&bytes(spread(9, 3), ImageFormat::Png), Side::Right).unwrap());
    assert_eq!((odd.width(), odd.height()), (4, 3));
}

#[test]
fn stacks_halves_in_the_asked_order() {
    let page = bytes(spread(8, 4), ImageFormat::Png);
    let a = open(split_and_merge(&page, Side::Right).unwrap()).into_rgb8();
    assert_eq!(a.dimensions(), (4, 8));
    assert_eq!((*a.get_pixel(1, 0), *a.get_pixel(1, 7)), (BLUE, RED));
    let b = open(split_and_merge(&page, Side::Left).unwrap()).into_rgb8();
    assert_eq!((*b.get_pixel(1, 0), *b.get_pixel(1, 7)), (RED, BLUE));
}

#[test]
fn rotates_clockwise() {
    let page = bytes(spread(6, 4), ImageFormat::Png);
    let green = Rgb([0, 255, 0]);
    let r = open(rotate(&page, 90).unwrap()).into_rgb8();
    assert_eq!((r.dimensions(), *r.get_pixel(3, 0)), ((4, 6), green));
    let l = open(rotate(&page, -90).unwrap()).into_rgb8();
    assert_eq!(*l.get_pixel(0, 5), green);
    assert!(rotate(&page, 45).is_none());
}

#[test]
fn grey_jpeg_stays_grey_and_bad_input_is_refused() {
    let grey = GrayImage::from_fn(64, 32, |x, _| Luma([if x < 32 { 20 } else { 230 }]));
    let half = open(split_in_half(&bytes(grey, ImageFormat::Jpeg), Side::Right).unwrap());
    assert!(matches!(half, DynamicImage::ImageLuma8(_)));
    assert!(half.into_luma8().get_pixel(20, 16).0[0] > 220);

    assert!(split_in_half(b"bukan gambar", Side::Left).is_none());
    let jpeg = bytes(spread(64, 64), ImageFormat::Jpeg);
    for cut in (0..jpeg.len()).step_by(3) {
        let _ = split_in_half(&jpeg[..cut], Side::Left);
    }
}

/// Prints the time for a typical double page: cargo test --release -- --nocapture timing
#[test]
fn timing() {
    let page = RgbImage::from_fn(3000, 2200, |x, y| {
        let v = ((x / 9) ^ (y / 7)) as u8;
        Rgb([v, v.wrapping_mul(3), (x as u8) / 2])
    });
    let jpeg = bytes(page, ImageFormat::Jpeg);
    let t = std::time::Instant::now();
    let out = split_and_merge(&jpeg, Side::Right).unwrap();
    println!("3000x2200 stack: {:?}, {} KB -> {} KB", t.elapsed(), jpeg.len() / 1024, out.len() / 1024);
}
