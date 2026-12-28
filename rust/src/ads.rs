//! Ad blocking for web pages, on top of Brave's `adblock` engine.

use std::fs;
use std::io;
use std::path::Path;

use adblock::lists::{FilterSet, ParseOptions};
use adblock::request::Request;
use adblock::Engine;

/// Pages choose their own class names, so one call never handles more than this.
const MAX_NAMES: usize = 5_000;

pub struct AdFilter {
    engine: Engine,
}

impl AdFilter {
    pub fn from_lists<T: Into<String>>(lists: impl IntoIterator<Item = T>) -> Self {
        let mut set = FilterSet::new(false);
        for list in lists {
            set.add_filter_list(list.into(), ParseOptions::default());
        }
        Self { engine: Engine::new_with_filter_set(set) }
    }

    /// Compiles filter lists into one file that opens fast.
    pub fn compile<P: AsRef<Path>>(lists: &[P], target: &Path) -> io::Result<()> {
        let mut texts = Vec::with_capacity(lists.len());
        for list in lists {
            texts.push(String::from_utf8_lossy(&fs::read(list)?).into_owned());
        }
        let partial = target.with_extension("part");
        fs::write(&partial, Self::from_lists(texts).engine.serialize())?;
        fs::rename(partial, target)
    }

    /// None for a damaged file, or one from another version of the engine.
    pub fn open(path: &Path) -> Option<Self> {
        let mut engine = Engine::default();
        engine.deserialize(&fs::read(path).ok()?).ok()?;
        Some(Self { engine })
    }

    /// `kinds` lists every type this request can have, because a web view does not always tell.
    /// An exception for one of them lets the request through.
    pub fn blocks(&self, url: &str, page: &str, kinds: &str) -> bool {
        let mut blocked = false;
        for kind in kinds.split(',') {
            let Ok(request) = Request::new(url, page, kind, "get") else {
                return false;
            };
            let result = self.engine.check_network_request(&request);
            if result.should_block() {
                blocked = true;
            } else if result.exception.is_some() {
                return false;
            }
        }
        blocked
    }

    /// Selectors of the empty boxes that ads leave on this page.
    pub fn page_selectors(&self, page: &str) -> Vec<String> {
        sorted(self.engine.url_cosmetic_resources(page).hide_selectors.into_iter().collect())
    }

    /// More selectors, for the names that the page really uses: `.class` and `#id`, one per line.
    pub fn name_selectors(&self, page: &str, names: &str) -> Vec<String> {
        let rules = self.engine.url_cosmetic_resources(page);
        if rules.generichide {
            return Vec::new();
        }
        let names = || names.lines().take(MAX_NAMES);
        let classes = names().filter_map(|name| name.strip_prefix('.'));
        let ids = names().filter_map(|name| name.strip_prefix('#'));
        sorted(self.engine.hidden_class_id_selectors(classes, ids, &rules.exceptions))
    }
}

/// Whether both addresses belong to the same site, such as `a.example.co.id` and `example.co.id`.
pub fn is_same_site(a: &str, b: &str) -> bool {
    !b.is_empty() && Request::new(a, b, "document", "get").is_ok_and(|request| !request.is_third_party)
}

fn sorted(mut selectors: Vec<String>) -> Vec<String> {
    selectors.retain(|selector| !selector.contains('\n'));
    selectors.sort_unstable();
    selectors.dedup();
    selectors
}
