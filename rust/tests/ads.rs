use kacacore::ads::{is_same_site, AdFilter};

const LIST: &str = "\
[Adblock Plus 2.0]
! a comment
||ads.example^
||tracker.example^$script,third-party
||popunder.example^$popup
/banner/*$image
@@||comic.example/banner/$image
@@||needed.example/ads.js$script
/ads.js
##.ad-box
###ad-top
##.promo > a
comic.example##.sponsor
comic.example#@#.ad-box
@@||quiet.example^$generichide
quiet.example##.own-rule
";

const PAGE: &str = "https://comic.example/chapter/1";

fn filter() -> AdFilter {
    AdFilter::from_lists([LIST])
}

#[test]
fn blocks_ads_and_keeps_the_page() {
    let f = filter();
    assert!(f.blocks("https://cdn.ads.example/a.js", PAGE, "script"));
    assert!(f.blocks("https://cdn.ads.example/x", PAGE, "script,xhr"));
    assert!(!f.blocks("https://img.comic.example/1.webp", PAGE, "image"));
    assert!(!f.blocks("https://notads.example/a.js", PAGE, "script"));
}

#[test]
fn respects_types_and_exceptions() {
    let f = filter();
    assert!(f.blocks("https://tracker.example/t.js", PAGE, "script"));
    assert!(!f.blocks("https://tracker.example/t.js", "https://tracker.example/", "script"));
    assert!(!f.blocks("https://tracker.example/t.png", PAGE, "image"));
    assert!(f.blocks("https://other.example/banner/1.png", PAGE, "image"));
    assert!(!f.blocks("https://comic.example/banner/1.png", PAGE, "image"));
    // Blocked as one type and allowed as the other: the page may need it
    assert!(!f.blocks("https://needed.example/ads.js", PAGE, "script,xhr"));
}

#[test]
fn popup_rules_only_apply_to_popups() {
    let f = filter();
    assert!(f.blocks("https://popunder.example/?z=1", PAGE, "popup"));
    assert!(!f.blocks("https://popunder.example/?z=1", PAGE, "image"));
    assert!(f.blocks("https://ads.example/landing", PAGE, "popup,subdocument"));
}

#[test]
fn finds_leftover_boxes() {
    let f = filter();
    let own = f.page_selectors(PAGE);
    assert!(own.contains(&".sponsor".to_owned()), "{own:?}");
    assert!(f.name_selectors(PAGE, ".ad-box\n#ad-top\n.text") == ["#ad-top"]);
    let other = "https://other.example/";
    assert_eq!(f.name_selectors(other, ".ad-box\n#ad-top\n.promo"), ["#ad-top", ".ad-box", ".promo > a"]);
    assert!(f.name_selectors(other, "ad-box\n\n.\n#").is_empty());
    let quiet = "https://quiet.example/";
    assert!(f.name_selectors(quiet, ".ad-box").is_empty());
    assert!(f.page_selectors(quiet).contains(&".own-rule".to_owned()));
}

#[test]
fn survives_strange_input() {
    let f = filter();
    for url in ["", "about:blank", "data:text/html,x", "https://", "blob:https://a.example/1", "https://exa mple/\u{0}"] {
        assert!(!f.blocks(url, PAGE, "script"), "{url}");
        f.blocks("https://ads.example/a.js", url, "script");
        f.page_selectors(url);
        f.name_selectors(url, ".ad-box");
    }
}

#[test]
fn knows_the_same_site() {
    assert!(is_same_site("https://img.manga.co.id/1", "https://manga.co.id/"));
    assert!(!is_same_site("https://lain.co.id/", "https://manga.co.id/"));
    assert!(!is_same_site("about:blank", "https://manga.co.id/"));
    assert!(!is_same_site("https://manga.co.id/", ""));
}

#[test]
fn compiled_file_gives_the_same_answers() {
    let dir = std::env::temp_dir().join(format!("yoruna-ads-{}", std::process::id()));
    std::fs::create_dir_all(&dir).unwrap();
    let (list, file) = (dir.join("list.txt"), dir.join("engine.dat"));
    std::fs::write(&list, LIST).unwrap();
    AdFilter::compile(&[&list], &file).unwrap();
    let f = AdFilter::open(&file).unwrap();
    assert!(f.blocks("https://cdn.ads.example/a.js", PAGE, "script"));
    assert!(!f.blocks("https://comic.example/banner/1.png", PAGE, "image"));

    let mut bytes = std::fs::read(&file).unwrap();
    bytes.truncate(bytes.len() / 2);
    std::fs::write(&file, &bytes).unwrap();
    assert!(AdFilter::open(&file).is_none());
    assert!(AdFilter::compile(&[dir.join("missing.txt")], &file).is_err());
    std::fs::remove_dir_all(&dir).unwrap();
}
