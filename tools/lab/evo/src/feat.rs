//! Что видит игрок и во что это превращается для сети. Те же признаки считает приложение (live/Champ.kt): порядок менять нельзя.
use crsim_env::env::Env;
use crsim_env::schema as S;
use crate::book::{Book, UDef};

#[derive(Clone, Copy)]
pub struct Un { pub mine: bool, pub id: i32, pub x: f32, pub y: f32, pub hp: f32, pub part: f32, pub deploy: f32, pub u: UDef }
impl Un { pub fn worth(&self) -> f32 { self.u.worth * self.part } }
/// Поле глазами одной стороны: мы внизу, x слева направо 0–18, y сверху вниз 0–32. Башни: свои король, левая, правая, чужие король, левая, правая — доля здоровья.
#[derive(Clone)]
pub struct View { pub el: f32, pub foe: f32, pub t: f32, pub tw: [f32; 6], pub hand: [i32; 4], pub next: i32, pub un: Vec<Un> }
impl View {
    pub fn of(e: &Env, seat: usize, b: &Book) -> Self {
        let o = e.obs(seat as i32); let n = o[S::H_ENTITY_COUNT].clamp(0, S::MAX_ENTITIES as i32) as usize; let mut un = Vec::with_capacity(n);
        for q in 0..n { let r = &o[S::HEADER_INTS + q * S::ENTITY_INTS..]; if r[S::E_KIND] != S::KIND_CHARACTER || r[S::E_HP] <= 0 { continue }
            if let Some(Some(u)) = b.units.get(r[S::E_ROW].max(0) as usize) { let m = r[S::E_MAX_HP].max(1) as f32; un.push(Un { mine: r[S::E_SIDE] == 0, id: r[S::E_ID], x: r[S::E_X] as f32 / 1000.0, y: 32.0 - r[S::E_Y] as f32 / 1000.0, hp: r[S::E_HP] as f32, part: (r[S::E_HP] as f32 / m).min(1.0), deploy: r[S::E_DEPLOY_MS].max(0) as f32 / 1000.0, u: *u }) } }
        let mut tw = [0.0; 6]; for k in 0..6 { tw[k] = o[S::H_TOWERS + 2 * k].max(0) as f32 / o[S::H_TOWERS + 2 * k + 1].max(1) as f32 }
        View { el: o[S::H_ELIXIR] as f32 / 1e4, foe: o[S::H_ENEMY_ELIXIR].max(0) as f32 / 1e4, t: o[S::H_TIME_MS] as f32 / 1e3, tw, hand: [0, 1, 2, 3].map(|k| o[S::H_HAND_CARD + k]), next: o[S::H_NEXT_CARD], un }
    }
}
/// Что соперник уже играл: номер карты, время, цена, здание ли.
#[derive(Clone, Default)]
pub struct Memory { pub foe: Vec<(i32, f32, f32, bool)>, pub mine: Vec<(usize, f32)> }

pub const ZONES: [f32; 7] = [6.5, 11.0, 15.0, 17.0, 21.0, 25.5, 99.0];
pub const N: usize = 268;
/// Признаки: 0–15 общее, 16–39 своя рука, 40–47 свои карты в пути, 48–215 поле, 216–247 враги впереди, 248–259 свои впереди, 260–267 память о сопернике.
pub fn features(v: &View, deck: &[(i32, f32); 8], m: &Memory, now: f32, f: &mut [f32]) {
    f.fill(0.0);
    f[0] = v.el / 10.0; f[1] = v.foe / 10.0; f[2] = v.t / 300.0; f[3] = (v.t >= 120.0) as i32 as f32; f[4] = (v.t >= 180.0) as i32 as f32; f[5] = (v.el >= 9.5) as i32 as f32;
    for k in 0..6 { f[6 + k] = v.tw[k] } for (q, k) in [1, 2, 4, 5].into_iter().enumerate() { f[12 + q] = (v.tw[k] > 0.0) as i32 as f32 }
    for (i, &(id, cost)) in deck.iter().enumerate() { if v.hand.contains(&id) { f[16 + i] = 1.0; if v.el >= cost { f[32 + i] = 1.0 } } if v.next == id { f[24 + i] = 1.0 } }
    for &(i, t) in m.mine.iter().rev().take(4) { if now - t < 1.9 { f[40 + i] = 1.0 } }
    let mut top: [[Option<&Un>; 2]; 2] = [[None; 2]; 2]; let mut own: [Option<&Un>; 2] = [None; 2]; let mut bl: Option<&Un> = None;
    for u in &v.un { let l = (u.x >= 9.0) as usize; let z = ZONES.iter().position(|&q| u.y < q).unwrap_or(6); let s = !u.mine as usize; f[48 + s * 84 + l * 42 + z * 6 + u.u.class] += u.worth() / 5.0;
        if u.mine { if !u.u.building && own[l].is_none_or(|o| u.y < o.y) { own[l] = Some(u) } }
        else if u.u.building { if bl.is_none_or(|o| u.y > o.y) { bl = Some(u) } }
        else if top[l][0].is_none_or(|o| u.y > o.y) { top[l][1] = top[l][0]; top[l][0] = Some(u) } else if top[l][1].is_none_or(|o| u.y > o.y) { top[l][1] = Some(u) } }
    for l in 0..2 { for k in 0..2 { if let Some(u) = top[l][k] { let o = 216 + l * 16 + k * 8; f[o] = 1.0; f[o + 1] = u.x / 18.0; f[o + 2] = u.y / 32.0; f[o + 3] = u.part * u.u.hp / 4000.0; f[o + 4] = u.u.speed / 2.4; f[o + 5] = u.u.tank as i32 as f32; f[o + 6] = u.u.fly as i32 as f32; f[o + 7] = u.u.range / 6.0 } }
        if let Some(u) = own[l] { let o = 248 + l * 6; f[o] = 1.0; f[o + 1] = u.x / 18.0; f[o + 2] = u.y / 32.0; f[o + 3] = u.part * u.u.hp / 4000.0; f[o + 4] = u.u.tank as i32 as f32; f[o + 5] = u.u.range / 6.0 } }
    if let Some(u) = bl { f[260] = 1.0; f[261] = u.x / 18.0; f[262] = u.y / 32.0 }
    let n = m.foe.len(); f[263] = m.foe.iter().rposition(|p| p.3).map_or(1.0, |i| ((n - 1 - i) as f32 / 8.0).min(1.0)); f[264] = (m.foe.iter().any(|p| p.3)) as i32 as f32;
    let mut seen: Vec<i32> = m.foe.iter().map(|p| p.0).collect(); seen.sort(); seen.dedup(); f[265] = seen.len() as f32 / 8.0;
    if let Some(p) = m.foe.last() { f[266] = ((now - p.1) / 10.0).clamp(0.0, 1.0); f[267] = p.2 / 7.0 } else { f[266] = 1.0 }
}

/// Куда сеть умеет ставить карты. Клетки войск общие, у Всадника и заклинаний свои; у заклинаний есть прицел по скоплению.
pub const HOG_AT: [(i32, i32); 16] = [(0, 18), (1, 17), (2, 17), (3, 17), (4, 17), (5, 17), (12, 17), (13, 17), (14, 17), (15, 17), (16, 17), (17, 18), (3, 21), (14, 21), (6, 18), (11, 18)];
pub const TROOP_AT: [(i32, i32); 46] = [(0, 18), (1, 17), (2, 17), (3, 17), (4, 17), (5, 17), (7, 17), (10, 17), (12, 17), (13, 17), (14, 17), (15, 17), (16, 17), (17, 18),
    (3, 19), (6, 19), (8, 19), (9, 19), (11, 19), (14, 19), (1, 21), (3, 21), (5, 21), (8, 21), (9, 21), (12, 21), (14, 21), (16, 21), (3, 23), (6, 23), (7, 24), (10, 24), (11, 23), (14, 23), (0, 25), (1, 27), (5, 26), (12, 26), (16, 27), (17, 25), (6, 29), (11, 29), (8, 31), (9, 31), (3, 29), (14, 29)];
/// Огненный шар: башни, перед башнями, лучшее скопление, скопление с башней. Бревно: клетки и лучшая полоса.
pub const BALL: usize = 6;
pub const LOG_AT: [(i32, i32); 10] = [(3, 17), (14, 17), (3, 21), (14, 21), (3, 26), (14, 26), (8, 19), (9, 19), (6, 23), (11, 23)];
/// Ход: карта колоды (8 — способность, 9 — ждать) и клетка; отрицательный x — прицел.
pub fn moves() -> Vec<(usize, i32, i32)> { let mut a = vec![(9, 0, 0), (8, 0, 0)]; for &(x, y) in &HOG_AT { a.push((0, x, y)) } for c in 1..6 { for &(x, y) in &TROOP_AT { a.push((c, x, y)) } } for k in 0..BALL as i32 { a.push((6, -1 - k, 0)) } for &(x, y) in &LOG_AT { a.push((7, x, y)) } a.push((7, -1, 0)); a }
/// Клетка с прицелом: скопление врагов в круге (с упреждением на полёт) или полоса Бревна.
pub fn aim(v: &View, c: usize, k: i32) -> Option<(i32, i32)> {
    let to = |x: f32, y: f32| (x.clamp(0.0, 17.9) as i32, y.clamp(0.0, 31.9) as i32);
    if c == 6 { return match k { -1 => Some((3, 6)), -2 => Some((14, 6)), -3 => Some((3, 9)), -4 => Some((14, 9)), _ => { let mut best = (0.0, None); for a in v.un.iter().filter(|a| !a.mine) { let (x, y) = (a.x, a.y + if a.u.building { 0.0 } else { a.u.speed * 0.8 });
            let mut s: f32 = v.un.iter().filter(|q| !q.mine && { let qy = q.y + if q.u.building { 0.0 } else { q.u.speed * 0.8 }; (q.x - x).powi(2) + (qy - y).powi(2) < 6.3 }).map(|q| q.worth()).sum();
            let near = [(3.5, 6.5, v.tw[4]), (14.5, 6.5, v.tw[5])].iter().any(|t| t.2 > 0.0 && (t.0 - x).powi(2) + (t.1 - y).powi(2) < 12.0); if k == -6 { if !near { continue } s += 1.5 } if s > best.0 { best = (s, Some(to(x, y))) } } best.1 } } }
    let mut best = (0.0, None); for a in v.un.iter().filter(|a| !a.mine && !a.u.fly && a.y > 6.0) { let y = (a.y + 1.5 + a.u.speed).clamp(17.0, 31.0); if y - a.y > 10.5 { continue }
        let s: f32 = v.un.iter().filter(|q| !q.mine && !q.u.fly && (q.x - a.x).abs() < 2.2 && q.y < y + 0.5 && y - q.y < 10.5).map(|q| q.worth().min(2.0)).sum(); if s > best.0 { best = (s, Some(to(a.x, y))) } } best.1
}
