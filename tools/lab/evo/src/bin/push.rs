//! Поиск толчков: какая карта рядом со Всадником, где и когда проводит его мимо здания к башне.
//! push sweep ПЛАН_НА_ЯДРО зерно > строки: напарник хx хy нx нy задержка здание зx зy когда | урон_башне без_напарника
use evo::*; use crsim_env::env::Env; use crsim_env::schema as S; use std::io::Write;
const MATES: [&str; 6] = ["IceGolemite", "IceSpirits", "Skeletons", "Knight", "Musketeer", "-"];
/// Здания и клетки: «двойные» здания встают на границу клеток, поэтому клетка — ближайшая.
const BLD: [&str; 6] = ["InfernoTower", "Cannon", "Tesla", "Tombstone", "BombTower", "GoblinCage"];
const AT: [(i32, i32); 8] = [(9, 10), (9, 11), (8, 10), (10, 11), (9, 13), (9, 12), (11, 11), (10, 10)];
/// Когда здание встаёт: секунды от посадки Всадника; −9 — стояло заранее.
const WHEN: [f32; 6] = [-9.0, 0.5, 1.0, 1.5, 2.0, 2.5];
struct Base { e: Env, hog: usize, mate: Option<usize>, bld: usize }
fn base(sh: &std::sync::Arc<crsim_env::ladder::Shared>, mate: &str, b: &str) -> Base {
    let me = Deck::of("HogRider IceGolemite IceSpirits Skeletons:1 Knight:1 Musketeer:2 Log Fireball", 16);
    let foe = Deck::of(&format!("{} Arrows Rocket Zap Poison Lightning Freeze Earthquake", b), 16); let mut e = Env::new(sh.clone());
    for s in 0..4000 { assert!(reset(&mut e, s, &me, &foe)); let h = slot_of(&e, 0, id_of(sh, "HogRider")); let m = if mate == "-" { Some(9) } else { slot_of(&e, 0, id_of(sh, mate)) }; let q = slot_of(&e, 1, id_of(sh, b));
        if let (Some(h), Some(m), Some(q)) = (h, m, q) { for _ in 0..120 { e.step(0, 0); } return Base { e, hog: h, mate: (mate != "-").then_some(m), bld: q } } }
    panic!("нет расклада {mate} {b}") }
#[derive(Clone, Copy)] pub struct V { hx: i32, hy: i32, mx: i32, my: i32, d: i32 }
/// Урон правой башне соперника за 11 секунд после посадки Всадника, доля её здоровья; −1 — ход не разрешён.
fn run(b: &Base, v: V, at: (i32, i32), when: f32, hog: i32) -> (f32, i32, i32) { let (mut hits, mut pass, mut last) = (0, 0, b.e.obs(0)[S::H_TOWERS + 10]);
    let mut e = b.e.clone(); let t0 = if when < -5.0 { 24 } else { 12 }; let th = t0 + (-v.d).max(0); let tm = t0 + v.d.max(0) - (-v.d).min(0).abs() * 0; let tm = if v.d < 0 { th + v.d } else { tm };
    let tb = if when < -5.0 { 0 } else { th + (when * 4.0).round() as i32 }; let end = th + 4 + 44; let tower = S::H_TOWERS + 10; let h0 = e.obs(0)[tower]; let (mut ph, mut pm) = (false, b.mate.is_none()); let mut pb = false;
    for t in 0..end { let mut a = [0, 0];
        if t >= th && !ph { let k = act(0, b.hog, v.hx, v.hy); if e.mask_of(0)[k as usize] == 0 { return (-1.0, 0, 0) } a[0] = k; ph = true }
        else if t >= tm && !pm { let k = act(0, b.mate.unwrap(), v.mx, v.my); if e.mask_of(0)[k as usize] == 0 { return (-1.0, 0, 0) } a[0] = k; pm = true }
        if t >= tb && !pb { let mut best = (99, 0); for dx in -1..=1 { for dy in -1..=1 { let (x, y) = (at.0 + dx, at.1 + dy); let k = act(1, b.bld, x, y); if e.mask_of(1)[k as usize] != 0 && dx * dx + dy * dy < best.0 { best = (dx * dx + dy * dy, k) } } } if best.1 != 0 { a[1] = best.1; pb = true } }
        e.step(a[0], a[1]); let o = e.obs(0); let n = o[S::H_ENTITY_COUNT].clamp(0, 200) as usize;
        // Удар Всадника 507: по башне столько разом не снимает больше никто из колоды.
        if last - o[tower] >= 500 { hits += (last - o[tower]) / 500 } last = o[tower];
        if pass == 0 { let (mut near, mut alive) = (false, false); for q in 0..n { let r = &o[S::HEADER_INTS + q * S::ENTITY_INTS..]; if r[S::E_KIND] != S::KIND_CHARACTER { continue } if r[S::E_SIDE] == 1 && r[S::E_FLAGS] & S::F_BUILDING != 0 { alive = true } if r[S::E_SIDE] == 0 && r[S::E_ROW] == hog { let (x, y) = (r[S::E_X] as f32 / 1000.0 - 14.5, 32.0 - r[S::E_Y] as f32 / 1000.0 - 6.5); if x * x + y * y < 6.5 { near = true } } } if near && alive { pass = 1 } }
        if e.fault().is_some() || e.done() { break } }
    ((h0 - e.obs(0)[tower]) as f32 / h0 as f32, hits, pass) }
fn main() { let z: Vec<String> = std::env::args().collect(); let n: usize = z[1].parse().unwrap(); let seed: u64 = z[2].parse().unwrap(); let t = tables(); let sh = shared(t, 5); let hog = id_of(&sh, "HogRider");
    let mut g: Vec<Vec<Base>> = vec![]; for m in MATES { g.push(BLD.iter().map(|b| base(&sh, m, b)).collect()) }
    // Один Всадник: сколько он снимает в каждом случае с каждой клетки.
    let hs: Vec<(i32, i32)> = (12..18).flat_map(|x| (17..21).map(move |y| (x, y))).collect(); let out = std::sync::Mutex::new(std::io::BufWriter::new(std::io::stdout()));
    if z.len() > 3 && z[3] == "lane" { for bi in 0..6 { for bx in 4..14 { for by in 7..15 { let mut o = format!("{bi} {bx} {by} |"); for (hx, hy) in [(17, 18), (17, 17), (16, 17), (15, 17), (14, 17), (13, 17), (12, 17)] { for w in [-9.0, 1.0, 1.75] { let r = run(&g[5][bi], V { hx, hy, mx: 0, my: 0, d: 0 }, (bx, by), w, hog); o += &format!(" {:.2},{},{}", r.0, r.1, r.2) } } println!("{o}") } } } return }
    // Второй этап: каждую находку проверяем во всех случаях, время напарника гуляет на четверть секунды, как на телефоне.
    if z.len() > 3 { let l: Vec<(usize, V)> = std::fs::read_to_string(&z[3]).unwrap().lines().map(|l| { let q: Vec<i32> = l.split_whitespace().map(|x| x.parse().unwrap()).collect(); (q[0] as usize, V { hx: q[1], hy: q[2], mx: q[3], my: q[4], d: q[5] }) }).collect(); let at = std::sync::atomic::AtomicUsize::new(0); let (at, l, g, out) = (&at, &l, &g, &out);
        std::thread::scope(|s| for _ in 0..2 { s.spawn(move || loop { let i = at.fetch_add(1, std::sync::atomic::Ordering::Relaxed); if i >= l.len() { break } let (m, v) = l[i]; let mut o = format!("{m} {} {} {} {} {} |", v.hx, v.hy, v.mx, v.my, v.d); for bi in 0..6 { for ai in 0..8 { for wi in 0..6 { let j = (bi + ai + wi) as i32 % 3 - 1; let mut u = v; if m < 5 { u.d += j } let r = run(&g[m][bi], u, AT[ai], WHEN[wi], hog); o += &format!(" {:.2},{},{}", r.0, r.1, r.2) } } } o.push('\n'); let mut w = out.lock().unwrap(); w.write_all(o.as_bytes()).unwrap(); w.flush().unwrap() }); }); return }
    let mut r0 = Rng::new(seed); let jobs: Vec<u64> = (0..2).map(|_| r0.next()).collect(); let g = &g; let out = &out; let hs = &hs;
    if seed == 1 { for (bi, _) in BLD.iter().enumerate() { for (ai, &at) in AT.iter().enumerate() { for (wi, &w) in WHEN.iter().enumerate() { let l: Vec<String> = hs.iter().map(|&(x, y)| { let r = run(&g[5][bi], V { hx: x, hy: y, mx: 0, my: 0, d: 0 }, at, w, hog); format!("{:.3},{},{}", r.0, r.1, r.2) }).collect(); writeln!(out.lock().unwrap(), "0 {bi} {ai} {wi} {}", l.join(" ")).unwrap(); } } } }
    std::thread::scope(|s| for &j in &jobs { s.spawn(move || { let mut r = Rng::new(j); let mut buf = String::new();
        for i in 0..n { let m = r.below(5); let (hx, hy) = hs[r.below(hs.len())]; let v = V { hx, hy, mx: (hx + r.below(9) as i32 - 5).clamp(8, 17), my: (hy + r.below(6) as i32 - 1).clamp(17, 24), d: r.below(21) as i32 - 12 }; if v.mx == hx && v.my == hy && v.d == 0 { continue }
            let bi = r.below(6); let ai = r.below(8); let wi = r.below(6); let (q, hi, pa) = run(&g[m][bi], v, AT[ai], WHEN[wi], hog); if q >= 0.0 { buf += &format!("1 {m} {} {} {} {} {} {bi} {ai} {wi} {q:.3} {hi} {pa}\n", v.hx, v.hy, v.mx, v.my, v.d) }
            if i % 500 == 499 { let mut o = out.lock().unwrap(); o.write_all(buf.as_bytes()).unwrap(); o.flush().unwrap(); buf.clear() } } out.lock().unwrap().write_all(buf.as_bytes()).unwrap(); }); }); }
