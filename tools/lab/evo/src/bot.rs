//! Соперники без сети: один код, разные привычки. Нужны, чтобы лига играла по-разному и любыми колодами.
use crate::book::Book;
use crate::feat::{Un, View};
use crate::Rng;

#[derive(Clone, Copy, Debug)]
pub struct Style { pub name: &'static str, /** С какого эликсира атакует. */ pub att: f32, /** Сколько капель угрозы терпит. */ pub def: f32, /** Доля атак от моста, остальные от короля. */ pub bridge: f32, pub spells: f32, /** Крутит дешёвые карты. */ pub cycle: f32, /** Случайность выбора. */ pub noise: f32, /** Решений между взглядами. */ pub lazy: u32, /** Тренер: свои клетки, без заклинаний по войскам. */ pub coach: bool }
pub const STYLES: [Style; 8] = [
    Style { name: "агрессивный", att: 6.0, def: 2.5, bridge: 0.9, spells: 0.6, cycle: 0.2, noise: 0.6, lazy: 2, coach: false },
    Style { name: "защитный", att: 9.6, def: 0.5, bridge: 0.4, spells: 0.7, cycle: 0.1, noise: 0.4, lazy: 2, coach: false },
    Style { name: "контроль", att: 8.5, def: 0.8, bridge: 0.6, spells: 1.0, cycle: 0.3, noise: 0.3, lazy: 1, coach: false },
    Style { name: "быстрый цикл", att: 7.0, def: 1.0, bridge: 0.9, spells: 0.6, cycle: 1.0, noise: 0.5, lazy: 1, coach: false },
    Style { name: "большая атака", att: 9.0, def: 1.5, bridge: 0.05, spells: 0.6, cycle: 0.0, noise: 0.4, lazy: 2, coach: false },
    Style { name: "у моста", att: 7.5, def: 1.2, bridge: 1.0, spells: 0.8, cycle: 0.2, noise: 0.8, lazy: 1, coach: false },
    Style { name: "тренер", att: 8.5, def: 1.0, bridge: 0.7, spells: 0.0, cycle: 0.2, noise: 0.5, lazy: 2, coach: true },
    Style { name: "растеряха", att: 7.0, def: 2.0, bridge: 0.5, spells: 0.3, cycle: 0.3, noise: 3.0, lazy: 4, coach: false },
];
/// Привычки для экзамена: в учёбе таких нет.
pub const EXAM: [Style; 3] = [
    Style { name: "экзамен: ровный", att: 8.0, def: 0.9, bridge: 0.6, spells: 0.9, cycle: 0.4, noise: 0.35, lazy: 1, coach: false },
    Style { name: "экзамен: напор", att: 6.8, def: 1.6, bridge: 0.8, spells: 0.8, cycle: 0.5, noise: 0.45, lazy: 1, coach: false },
    Style { name: "экзамен: терпеливый", att: 9.8, def: 0.7, bridge: 0.2, spells: 0.9, cycle: 0.0, noise: 0.25, lazy: 1, coach: false },
];
#[derive(Clone)]
pub struct Bot { pub s: Style, pub r: u64, tick: u32, lane: usize, push: f32 }
impl Bot {
    pub fn new(s: Style, seed: u64) -> Self { Bot { s, r: seed | 1, tick: 0, lane: (seed >> 9) as usize & 1, push: -99.0 } }
    /// Ход: место руки и клетка нашего взгляда.
    pub fn play(&mut self, v: &View, b: &Book) -> Option<(usize, i32, i32)> {
        self.tick += 1; if self.tick % self.s.lazy != 0 { return None } let mut r = Rng(self.r); r.next(); let a = self.think(v, b, &mut r); self.r = r.0 | 1; a }
    fn think(&mut self, v: &View, b: &Book, r: &mut Rng) -> Option<(usize, i32, i32)> {
        let s = self.s; let can: Vec<(usize, &crate::book::CDef)> = (0..4).filter_map(|k| b.card(v.hand[k]).map(|c| (k, c))).filter(|(_, c)| c.cost <= v.el + 0.01).collect(); if can.is_empty() { return None }
        // Угроза на дорожке: чужие войска у реки и ближе минус свои рядом.
        let mut th = [0.0f32; 2]; let mut worst: [Option<&Un>; 2] = [None; 2];
        for u in v.un.iter().filter(|u| u.y > 12.5) { let l = (u.x >= 9.0) as usize; if u.mine { if !u.u.building || u.u.range > 3.0 { th[l] -= u.worth() * 0.8 } } else if !u.u.building { th[l] += u.worth() * if u.u.tank { 1.3 } else { 1.0 }; if worst[l].is_none_or(|w| w.worth() + w.y * 0.05 < u.worth() + u.y * 0.05) { worst[l] = Some(u) } } }
        let l = (th[1] > th[0]) as usize;
        if th[l] > s.def { if let Some(w) = worst[l] { let crowd = v.un.iter().filter(|q| !q.mine && (q.x - w.x).powi(2) + (q.y - w.y).powi(2) < 9.0).count(); let sum: f32 = v.un.iter().filter(|q| !q.mine && (q.x - w.x).powi(2) + (q.y - w.y).powi(2) < 6.0).map(|q| q.worth()).sum();
            let mut best = (0.0f32, None); for &(k, c) in &can { let mut q; let (x, y);
                if c.kind == 2 { if s.coach || r.f() > s.spells { continue } if c.r < 0.5 || c.dmg < 50.0 { continue } q = sum.min(c.cost * 1.8) - c.cost * 0.75; if crowd < 3 && w.u.hp > c.dmg * 2.5 { q -= 1.5 } x = w.x; y = (w.y + w.u.speed * 0.9).min(31.0); if !c.any { continue } }
                else { let u = c.unit?; if w.u.fly && !u.air && !u.building { continue } if u.tank && !u.building { continue } q = (c.cost * 0.7).min(th[l]) + 0.6 - 0.18 * c.cost; if u.building && w.u.tank { q += 1.6 } if u.building && !w.u.tank { q -= 0.5 } if crowd >= 4 && u.aoe > 0.0 { q += 1.2 } if crowd >= 3 && c.n == 1 && u.aoe == 0.0 && !u.building { q -= 0.4 } if c.n >= 3 && w.u.aoe > 0.0 { q -= 1.0 } if c.n >= 3 && w.u.tank { q += 0.8 }
                    if u.building { x = if s.coach { 8.5 } else if l == 0 { 7.5 } else { 10.5 }; y = if s.coach { 21.0 } else { 20.0 + 2.0 * r.f() } } else if u.range > 3.0 { x = if l == 0 { w.x.max(4.0) + 2.5 } else { w.x.min(14.0) - 2.5 }; y = (w.y + 5.0).clamp(18.0, 28.0) } else { x = w.x + r.f() - 0.5; y = (w.y + 1.0).clamp(17.0, 28.0) } }
                q += r.gauss() * s.noise * 0.4; if q > best.0 { best = (q, Some((k, x as i32, y as i32))) } } if best.1.is_some() { return best.1 } } }
        // Добить башню заклинанием.
        for (t, x) in [(4, 3), (5, 14)] { if v.tw[t] > 0.0 && v.tw[t] < 0.12 { for &(k, c) in &can { if c.kind == 2 && c.any && c.dmg > 120.0 { return Some((k, x, 6)) } } } }
        let att = s.att - if v.t >= 120.0 { 1.0 } else { 0.0 }; let follow = v.t - self.push < 5.0;
        if v.el >= att || follow && v.el >= 4.0 { if !follow { let k = [v.tw[4] + 0.3 * r.f(), v.tw[5] + 0.3 * r.f()]; self.lane = if v.tw[4] <= 0.0 { 1 } else if v.tw[5] <= 0.0 { 0 } else { (k[1] < k[0]) as usize } } let l = self.lane; let bx = if l == 0 { 3 } else { 14 };
            let mut best = (-9.0f32, None); for &(k, c) in &can { let (q, x, y); if c.kind == 2 { if c.name == "GoblinBarrel" || c.name == "Graveyard" { q = 2.0; x = bx; y = if c.name == "Graveyard" { 8 } else { 6 } } else { continue } } else { let u = c.unit?; if u.building && c.name != "Xbow" && c.name != "Mortar" { if c.name == "Elixir_Collector" { q = 1.5; x = 9; y = 26 } else { continue } } else if c.name == "Xbow" { q = 2.5; x = bx; y = 18 }
                else if c.name == "Miner" { q = 1.5; x = bx; y = 9 } else { let big = u.tank || c.cost >= 5.0; q = if follow { if u.range > 2.5 || u.aoe > 0.0 { 2.0 } else { 1.0 } } else if u.tank { 3.0 } else if big { 2.0 } else { 1.0 - 0.2 * (u.range > 3.0) as i32 as f32 }; let front = follow || r.f() < s.bridge || u.speed > 2.0; x = if front { bx + (r.below(3) as i32 - 1) } else { 8 + r.below(2) as i32 }; y = if front { 17 + (follow && u.range > 2.5) as i32 * 2 } else { 30 } } }
                let q = q + r.gauss() * s.noise * 0.5; if q > best.0 { best = (q, Some((k, x, y))) } } if best.1.is_some() { if !follow { self.push = v.t } return best.1 } }
        if v.el >= 9.3 || v.el >= 6.0 && r.f() < s.cycle * 0.08 { let c = can.iter().filter(|(_, c)| c.kind == 0).min_by(|a, b| a.1.cost.total_cmp(&b.1.cost))?; return Some((c.0, 8 + r.below(2) as i32, 30)) }
        None }
}
