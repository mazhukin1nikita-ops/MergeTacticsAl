//! Общее для эволюции и опытов: запуск боёв crsim, клетки нашего поля (x слева 0–17, y сверху 0–31 глазами нижнего игрока), случайные числа.
use std::path::PathBuf;
use std::sync::Arc;

use crsim_env::config::{EnvConfig, SideSetup};
use crsim_env::env::Env;
use crsim_env::ladder::{ResetArgs, Shared};
use crsim_env::schema as S;
use crsim_tables::battle::data::game_tables::GameTables;

pub struct Rng(pub u64);
impl Rng {
    pub fn new(s: u64) -> Self { let mut r = Rng(s.wrapping_mul(0x9E37_79B9_7F4A_7C15) ^ 0xD1B5_4A32_D192_ED03); if r.0 == 0 { r.0 = 1 } for _ in 0..4 { r.next(); } r }
    pub fn next(&mut self) -> u64 { self.0 ^= self.0 << 13; self.0 ^= self.0 >> 7; self.0 ^= self.0 << 17; self.0.wrapping_mul(0x2545_F491_4F6C_DD1D) }
    pub fn below(&mut self, n: usize) -> usize { ((self.next() >> 32) as usize * n) >> 32 }
    pub fn f(&mut self) -> f32 { (self.next() >> 40) as f32 / (1u64 << 24) as f32 }
    pub fn gauss(&mut self) -> f32 { let a = self.f().max(1e-7); let b = self.f(); (-2.0 * a.ln()).sqrt() * (std::f32::consts::TAU * b).cos() }
}

pub fn tables() -> Arc<GameTables> {
    let dir = std::env::var("TABLES").expect("укажи TABLES — папку таблиц игры для crsim");
    Arc::new(GameTables::load(&PathBuf::from(dir)).expect("таблицы"))
}
pub fn shared(t: Arc<GameTables>, ticks: i32) -> Arc<Shared> { Shared::new(t, EnvConfig::default().without_fault_bundles().with_decision_ticks(ticks)).expect("симулятор") }

/// Колода одной стороны: имена таблиц игры, облики (0 — обычный, 1 — эволюция, 2 — герой), уровни карт и башен.
#[derive(Clone)]
pub struct Deck { pub cards: Vec<String>, pub forms: Vec<i32>, pub levels: Vec<i32>, pub tower: i32 }
impl Deck {
    pub fn of(s: &str, level: i32) -> Self {
        let mut d = Deck { cards: vec![], forms: vec![], levels: vec![], tower: level };
        for w in s.split_whitespace() { let (n, f) = w.split_once(':').unwrap_or((w, "0")); d.cards.push(n.to_owned()); d.forms.push(f.parse().unwrap()); d.levels.push(level); }
        assert_eq!(d.cards.len(), 8, "{s}"); d
    }
    fn setup(&self) -> SideSetup { SideSetup { king_level: self.tower, tower_level: self.tower, card_levels: self.levels.clone(), ..SideSetup::standard(&EnvConfig::default()) } }
}
pub fn reset(e: &mut Env, seed: i32, a: &Deck, b: &Deck) -> bool {
    e.reset(&ResetArgs { seed, decks: [a.cards.clone(), b.cards.clone()], slots: [a.forms.clone(), b.forms.clone()], setups: [Some(a.setup()), Some(b.setup())] }).is_ok() && e.fault().is_none()
}
/// Ход стороны `seat` картой из места `slot` в клетку нашего поля. Верхний игрок видит поле повёрнутым.
pub fn act(seat: usize, slot: usize, x: i32, y: i32) -> i32 { let (c, r) = if seat == 0 { (x, 31 - y) } else { (17 - x, y) }; S::play(slot as i32, c, r) }
/// В каком месте руки лежит карта с номером `id`.
pub fn slot_of(e: &Env, seat: usize, id: i32) -> Option<usize> { (0..4).find(|&k| e.obs(seat as i32)[S::H_HAND_CARD + k] == id) }
pub fn id_of(sh: &Shared, name: &str) -> i32 { sh.vocabulary.names().iter().position(|n| n == name).unwrap_or_else(|| panic!("нет карты {name}")) as i32 }
pub mod book;
pub mod bot;
pub mod feat;
pub mod game;
pub mod net;
