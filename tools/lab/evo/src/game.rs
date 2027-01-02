//! Бой двух игроков: сеть (с задержкой телефона) или бот. Отсюда же — запись решений для учёбы и разбор поражений.
use std::collections::{HashMap, VecDeque};
use std::sync::Arc;

use crsim_env::env::Env;
use crsim_env::ladder::Shared;
use crsim_env::schema as S;

use crate::book::Book;
use crate::bot::Bot;
use crate::feat::{self, Memory, View, N};
use crate::net::{softmax, Net, Run, Step};
use crate::{reset, Deck, Rng};

pub const TICKS: i32 = 8;
/// Решение раз в 0,4 с; сеть видит поле с опозданием на два решения, а карта садится ещё через секунду: вместе 1,8 с, как на телефоне.
pub const DELAY: usize = 2;
pub const GAMMA: f32 = 0.997;
pub const LAMBDA: f32 = 0.95;

#[derive(Clone)]
pub enum Who { Net { net: Arc<Net>, greedy: bool, delay: usize }, Bot(Bot) }
#[derive(Clone)]
pub struct Seat { pub who: Who, pub deck: [(i32, f32); 8], pub mem: Memory, hist: VecDeque<View>, soon: Vec<(f32, i32, f32, bool)> }
impl Seat { pub fn new(who: Who, d: &Deck, b: &Book) -> Self { let mut deck = [(0, 0.0); 8]; for (i, n) in d.cards.iter().enumerate() { let id = b.names.iter().position(|q| q == n).unwrap_or_else(|| panic!("нет карты {n}")) as i32; deck[i] = (id, b.card(id).unwrap_or_else(|| panic!("нет {n}")).cost) } Seat { who, deck, mem: Memory::default(), hist: VecDeque::new(), soon: vec![] } } }
#[derive(Clone)]
pub struct Snap { pub env: Env, pub seats: [Seat; 2], pub me: usize }

#[derive(Default, Clone)]
pub struct Tale { /** 1 — выиграл нижний, 0,5 — ничья. */ pub p: f32, pub crowns: [i32; 2], pub secs: f32, pub leak: [f32; 2], pub hogs: [i32; 2], pub hits: [f32; 2], pub skill: [i32; 2], pub plays: [[u32; 9]; 2], pub cells: HashMap<(usize, i32, i32), u32>, /** Кто стоял ближе всех, когда башня теряла здоровье. */ pub killers: HashMap<(usize, i32), f32>, /** Башен потеряно без единой карты в ответ за пять секунд. */ pub idle: [i32; 2], pub bad: bool }
pub struct Ring { pub sh: Arc<Shared>, pub b: Arc<Book>, pub moves: Arc<Vec<(usize, i32, i32)>>, run: Run, p: Vec<f32> }
fn worthy(tw: &[f32; 6]) -> f32 { let s = |k: usize| tw[k + 1] + tw[k + 2] + 0.5 * tw[k] + 0.4 * ((tw[k + 1] > 0.0) as i32 + (tw[k + 2] > 0.0) as i32) as f32; s(0) - s(3) }

impl Ring {
    pub fn new(sh: Arc<Shared>, b: Arc<Book>) -> Self { Ring { sh, b, moves: Arc::new(feat::moves()), run: Run::default(), p: vec![] } }
    pub fn start(&self, seed: i32, a: &Deck, b: &Deck, wa: Who, wb: Who) -> Snap { let mut e = Env::new(self.sh.clone()); let ok = reset(&mut e, seed, a, b); assert!(ok, "расклад не начался: {:?} {:?} {:?}", a.cards, b.cards, e.fault()); Snap { env: e, seats: [Seat::new(wa, a, &self.b), Seat::new(wb, b, &self.b)], me: 0 } }
    /// Разрешённые ходы сети и сами действия симулятора.
    fn open(&self, e: &Env, seat: usize, s: &Seat, v: &View, seen: &View, o: &mut Vec<u16>, act: &mut Vec<i32>) { o.clear(); act.clear(); let m = e.mask_of(seat as i32); o.push(0); act.push(0); let mut slot = [9usize; 8]; for (i, d) in s.deck.iter().enumerate() { if v.el >= d.1 { if let Some(k) = (0..4).find(|&k| v.hand[k] == d.0) { slot[i] = k } } }
        for (i, &(c, x, y)) in self.moves.iter().enumerate().skip(1) { if c == 8 { for k in 0..S::ABILITY_SLOTS { let a = S::ability(k); if m[a as usize] != 0 { o.push(i as u16); act.push(a); break } } continue } let k = slot[c]; if k > 3 { continue }
            let (x, y) = if x < 0 { match feat::aim(seen, c, x) { Some(q) => q, None => continue } } else { (x, y) }; let a = S::play(k as i32, x, 31 - y); if m[a as usize] != 0 { o.push(i as u16); act.push(a) } } }
    /// Играет бой до конца (или `secs` секунд). Если задан `book`, пишет решения сети стороны `s.me`; `hard` получает снимки за 10 секунд до потерянной башни.
    pub fn play(&mut self, mut s: Snap, r: &mut Rng, mut rec: Option<&mut Vec<Step>>, mut hard: Option<&mut Vec<Snap>>) -> Tale {
        let mut t = Tale::default(); let mut f = vec![0.0f32; N]; let (mut o, mut act) = (vec![], vec![]); let me = s.me; let first = rec.as_ref().map_or(0, |v| v.len()); let mut rw: Vec<f32> = vec![]; let mut keep: VecDeque<(f32, Snap)> = VecDeque::new(); let mut last = [[1.0f32; 6]; 2]; let mut lastplay = [0.0f32; 2]; let mut hp = [0.0f32; 2]; let mut n = 0u32; let mut old = f32::NAN;
        for k in 0..2 { last[k] = View::of(&s.env, k, &self.b).tw }
        loop { let now = s.env.obs(0)[S::H_TIME_MS] as f32 / 1e3; let mut a = [0i32; 2];
            if hard.is_some() && n % 10 == 0 { if keep.len() > 5 { keep.pop_front(); } keep.push_back((now, s.clone())) } n += 1;
            for k in 0..2 { let v = View::of(&s.env, k, &self.b); let st = &mut s.seats[k];
                let mut i = 0; while i < st.soon.len() { if st.soon[i].0 <= now { let q = st.soon.remove(i); st.mem.foe.push((q.1, q.0, q.2, q.3)) } else { i += 1 } }
                if k == me { let w = worthy(&v.tw); if !old.is_nan() && rec.is_some() { if let Some(l) = rw.last_mut() { *l += w - old } } old = w }
                // Разбор: кто снял здоровье с башни.
                for q in 0..3 { let d = last[k][q] - v.tw[q]; if d > 0.0 { let c = [(9.0, 29.0), (3.5, 25.5), (14.5, 25.5)][q]; if let Some(u) = v.un.iter().filter(|u| !u.mine).min_by(|a, b| ((a.x - c.0).powi(2) + (a.y - c.1).powi(2)).total_cmp(&((b.x - c.0).powi(2) + (b.y - c.1).powi(2)))) { let id = s.env.obs(k as i32)[S::HEADER_INTS..].chunks_exact(S::ENTITY_INTS).find(|r| r[S::E_ID] == u.id).map_or(-1, |r| r[S::E_ROW]); *t.killers.entry((k, id)).or_default() += d }
                    if v.tw[q] <= 0.0 && q > 0 { if now - lastplay[k] > 5.0 { t.idle[k] += 1 } if k == me { if let Some(h) = hard.as_deref_mut() { if let Some((_, z)) = keep.iter().rev().find(|z| now - z.0 >= 10.0) { h.push(z.clone()) } } } } } } last[k] = v.tw;
                if v.el >= 9.99 { t.leak[k] += 0.4 / if v.t >= 180.0 { 0.93 } else if v.t >= 120.0 { 1.4 } else { 2.8 } }
                let mut pick: Option<(usize, i32)> = None; let mut told = false; let mut spot = (0i32, 0i32);
                match &mut st.who {
                    Who::Bot(b) => { if let Some((h, x, y)) = b.play(&v, &self.b) { let m = s.env.mask_of(k as i32); let mut q = (99, 0); for dy in -2..=2 { for dx in -2..=2 { let (x, y) = (x + dx, y + dy); if !(0..18).contains(&x) || !(0..32).contains(&y) { continue } let z = S::play(h as i32, x, 31 - y); if m[z as usize] != 0 && dx * dx + dy * dy < q.0 { q = (dx * dx + dy * dy, z) } } } if q.1 != 0 { a[k] = q.1; spot = (x, y); pick = st.deck.iter().position(|d| d.0 == v.hand[h]).map(|c| (c, q.1)) } } st.hist.push_back(v.clone()); while st.hist.len() > DELAY + 1 { st.hist.pop_front(); } told = k == me && rec.is_some() }
                    Who::Net { net, greedy, delay } => { let (net, greedy, delay) = (net.clone(), *greedy, *delay); st.hist.push_back(v.clone()); while st.hist.len() > delay + 1 { st.hist.pop_front(); } let mut seen = st.hist[0].clone(); seen.el = v.el; seen.foe = v.foe; seen.t = v.t; seen.hand = v.hand; seen.next = v.next;
                        self.open(&s.env, k, &s.seats[k], &v, &seen, &mut o, &mut act);
                        if o.len() > 1 { let st = &s.seats[k]; feat::features(&seen, &st.deck, &st.mem, now, &mut f); net.run(&f, &mut self.run); softmax(&self.run.o, &o, &mut self.p); let j = if greedy { (0..o.len()).max_by(|&a, &b| self.p[a].total_cmp(&self.p[b])).unwrap() } else { let mut z = r.f(); let mut j = 0; while j + 1 < o.len() && z > self.p[j] { z -= self.p[j]; j += 1 } j };
                            a[k] = act[j]; let mv = self.moves[o[j] as usize]; if mv.0 != 9 { pick = Some((mv.0, act[j])); if mv.0 < 8 { *t.cells.entry(mv).or_default() += 1 } }
                            if k == me { if let Some(d) = rec.as_deref_mut() { d.push(Step { f: f.clone(), open: o.clone(), pick: j, lp: self.p[j].max(1e-9).ln(), v: self.run.o[net.a], adv: 0.0, ret: 0.0 }); rw.push(0.0) } } }
                        else if k == me { rw.push(f32::NAN); rw.pop(); } } }
                // Ход бота глазами сети: учимся повторять его, прежде чем играть самой.
                if told { let mut seen = s.seats[k].hist[0].clone(); seen.el = v.el; seen.foe = v.foe; seen.t = v.t; seen.hand = v.hand; seen.next = v.next; self.open(&s.env, k, &s.seats[k], &v, &seen, &mut o, &mut act);
                    let j = match pick { None => Some(0), Some((c, _)) => { let (bx, by) = spot; let mut q = (9.1f32, None); for (j, &i) in o.iter().enumerate() { let mv = self.moves[i as usize]; if mv.0 != c { continue } let at = if mv.1 < 0 { feat::aim(&seen, c, mv.1) } else { Some((mv.1, mv.2)) }; if let Some((x, y)) = at { let d = ((x - bx).pow(2) + (y - by).pow(2)) as f32 - if mv.1 < 0 { 0.5 } else { 0.0 }; if d < q.0 { q = (d, Some(j)) } } } q.1 } };
                    if o.len() > 1 { if let Some(j) = j { let st = &s.seats[k]; feat::features(&seen, &st.deck, &st.mem, now, &mut f); if let Some(d) = rec.as_deref_mut() { d.push(Step { f: f.clone(), open: o.clone(), pick: j, lp: 0.0, v: 0.0, adv: 0.0, ret: 0.0 }); rw.push(0.0) } } } }
                if let Some((c, _)) = pick { t.plays[k][c] += 1; lastplay[k] = now; if c == 8 { t.skill[k] += 1 } else { let d = s.seats[k].deck[c]; s.seats[k].mem.mine.push((c, now)); let bl = self.b.card(d.0).is_some_and(|q| q.kind == 1); s.seats[1 - k].soon.push((now + 1.0, d.0, d.1, bl)); if self.b.names[d.0 as usize] == "HogRider" { t.hogs[k] += 1 } } } }
            s.env.step(a[0], a[1]); if s.env.fault().is_some() { t.bad = true; break } if s.env.done() { break }
            for k in 0..2 { let o = s.env.obs(k as i32); let z = (o[S::H_TOWERS + 8] + o[S::H_TOWERS + 10]) as f32; if hp[k] > 0.0 && hp[k] - z >= 500.0 && t.hogs[k] > 0 { t.hits[k] += ((hp[k] - z) / 500.0).floor() } hp[k] = z } }
        let i = s.env.info(); t.p = match i[S::I_WINNER] { 0 => 1.0, 1 => 0.0, _ => 0.5 }; t.crowns = [i[S::I_CROWNS_0], i[S::I_CROWNS_1]]; t.secs = i[S::I_TICK] as f32 / 20.0;
        if let Some(d) = rec { if t.bad { d.truncate(first); return t } let n = d.len() - first; if n > 0 { let v = View::of(&s.env, me, &self.b); let w = worthy(&v.tw); rw[n - 1] += w - old; let win = if me == 0 { t.p } else { 1.0 - t.p }; rw[n - 1] += (win - 0.5) * 3.0;
            if matches!(s.seats[me].who, Who::Bot(_)) { let mut g = 0.0; for i in (0..n).rev() { g = rw[i] + GAMMA * g; d[first + i].ret = g } return t }
            let mut g = 0.0; let mut nv = 0.0; for i in (0..n).rev() { let x = &mut d[first + i]; let dl = rw[i] + GAMMA * nv - x.v; g = dl + GAMMA * LAMBDA * g; x.adv = g; x.ret = g + x.v; nv = x.v } } }
        t }
}
