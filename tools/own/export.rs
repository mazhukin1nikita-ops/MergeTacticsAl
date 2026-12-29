//! Проигрывает записанные бои и выгружает поле перед ходами. Вход (stdin) — текст от feed.py, выход — PREFIX.h (заголовки по 160 байт), PREFIX.e (войска по 10 байт), PREFIX.t (итог боя строкой).
use std::io::{self, BufRead, BufWriter, Write};
use std::path::PathBuf; use std::sync::Arc; use std::collections::VecDeque;
use crsim_env::config::{EnvConfig, SideSetup}; use crsim_env::fault; use crsim_env::ladder::{LadderEnv, ResetArgs, Shared}; use crsim_env::out::Buffers; use crsim_env::schema as s; use crsim_env::random::SplittableRandom;
use crsim_tables::battle::data::game_tables::GameTables;
#[derive(Clone)] struct Play { t: i32, name: String, x: i32, y: i32, ability: bool }
struct Want { t: i32, side: usize, play: i32, d: i32, upto: i32 }
fn main() -> Result<(), Box<dyn std::error::Error>> {
    let a: Vec<String> = std::env::args().collect(); let pre = &a[2];
    let tables = Arc::new(GameTables::load(&PathBuf::from(&a[1])).map_err(|e| format!("{e}"))?);
    let shared = Shared::new(tables, EnvConfig::default().without_fault_bundles().with_decision_ticks(1))?;
    if let Some(p) = a.get(3) { std::fs::write(p, shared.vocabulary.names().join("\n"))?; }
    let mut hf = BufWriter::with_capacity(1 << 20, std::fs::File::create(format!("{pre}.h"))?); let mut ef = BufWriter::with_capacity(1 << 20, std::fs::File::create(format!("{pre}.e"))?); let mut tf = BufWriter::new(std::fs::File::create(format!("{pre}.t"))?);
    let mut eoff: u32 = 0; let inp = io::stdin(); let mut it = inp.lock().lines().map(|l| l.unwrap());
    fault::quiet_panics();
    let mut env = LadderEnv::new(shared.clone()); let mut buf = Buffers::default();
    while let Some(h) = it.next() {
        // B номер коронА коронБ кор0 бок0a бок0b кор1 бок1a бок1b лига доляХодов доляОжиданий башниА башниБ
        let h: Vec<&str> = h.split(' ').collect(); let g = |i: usize| h[i].parse::<i32>().unwrap(); let id = g(1) as u32; let cr = [g(2), g(3)]; let hp = [g(4), g(5), g(6), g(7), g(8), g(9)]; let lg = g(10) as u8; let pp = g(11); let pw = g(12);
        let mut decks = [Vec::new(), Vec::new()]; let mut slots = [Vec::new(), Vec::new()]; let mut lv = [Vec::new(), Vec::new()];
        for k in 0..16 { let l = it.next().unwrap(); let z: Vec<&str> = l.split('\t').collect(); decks[k / 8].push(z[0].to_string()); slots[k / 8].push(z[1].parse::<i32>()?); lv[k / 8].push(z[2].parse::<i32>()?); }
        let n: usize = it.next().unwrap().parse()?; let mut q: [VecDeque<Play>; 2] = Default::default(); let mut all: [Vec<Play>; 2] = Default::default();
        for _ in 0..n { let l = it.next().unwrap(); let z: Vec<&str> = l.split('\t').collect(); let p = Play { t: z[0].parse()?, name: z[2].to_string(), x: z[3].parse()?, y: z[4].parse()?, ability: z[2] == "-" }; let k = z[1].parse::<usize>()?; q[k].push_back(p.clone()); if !p.ability { all[k].push(p) } }
        let tw = |i: usize| (h[13 + i * 2].to_string(), g(14 + i * 2)); let st: Vec<Option<SideSetup>> = (0..2).map(|i| { let (n, l) = tw(i); Some(SideSetup { towers: n, king_level: l, tower_level: l, card_levels: lv[i].clone() }) }).collect();
        let args = ResetArgs { seed: 1, decks: decks.clone(), slots, setups: [st[0].clone(), st[1].clone()] };
        let mut rnd = SplittableRandom::new(id as i64 * 7919 + 17); let mut r = |n: i32| (rnd.next_int() & 0x7fffffff) % n;
        // Что записать: перед ходами и случайные ожидания.
        let mut want: Vec<Want> = Vec::new(); let last = all.iter().flat_map(|v| v.last()).map(|p| p.t).max().unwrap_or(0);
        for k in 0..2 { for (i, p) in all[k].iter().enumerate() { if r(1000) < pp { let d = 4 + r(8); want.push(Want { t: (p.t - d).max(0), side: k, play: i as i32, d, upto: p.t }) } }
            let mut t = 78 + r(5); while t < last { if r(1000) < pw { let d = 4 + r(8); if !all[k].iter().any(|p| p.t > t && p.t < t + d + 5) { want.push(Want { t, side: k, play: -1, d, upto: t }) } } t += 5; } }
        want.sort_by_key(|w| w.t); let mut want: VecDeque<Want> = want.into();
        let made = fault::caught(|| env.reset(&mut buf.out(), &args)); match made { Ok(Ok(())) => {} Ok(Err(e)) => { writeln!(tf, "{id} отказ {e}")?; continue } Err(_) => { writeln!(tf, "{id} отказ паника")?; continue } }
        let mut rows: Vec<(Vec<u8>, Vec<u8>, i32, usize)> = Vec::new(); let (mut placed, mut lost) = (0, 0); let mut broke = [i32::MAX; 2]; let mut late = 0i64;
        let run = fault::caught(|| { let mut seen = -1;
            while !env.done() && env.fault().is_none() && env.tick() < last + 1500 {
                let t = env.tick(); let mut again: Vec<Want> = Vec::new();
                while want.front().is_some_and(|w| w.t <= t) { let w = want.pop_front().unwrap(); if seen != t { env.look(&mut buf.out()); seen = t }
                    let o = buf.seat(w.side as i32); let el = o[s::H_ELIXIR];
                    // Свои карты в пути: сыграны после этого кадра, но раньше нужного хода.
                    let pend: Vec<&Play> = if w.play >= 0 { all[w.side][..w.play as usize].iter().filter(|p| p.t >= t).collect() } else { Vec::new() };
                    let name = |c: i32| if c >= 0 { shared.vocabulary.names()[c as usize].as_str() } else { "" };
                    let cost = |k: usize| o[s::H_HAND_COST + k] * 10_000; let mut free = el - o[s::H_ELIXIR_RESERVED]; for p in &pend { if let Some(k) = (0..4).find(|&k| name(o[s::H_HAND_CARD + k]) == p.name) { free -= cost(k) } }
                    let live = |k: usize| o[s::H_HAND_CARD + k] >= 0 && o[s::H_HAND_PENDING + k] == 0 && !pend.iter().any(|p| p.name == name(o[s::H_HAND_CARD + k])); let can: u8 = (0..4).map(|k| if live(k) && cost(k) <= free { 1u8 << k } else { 0 }).sum();
                    let (mut slot, mut tile) = (0usize, 0i32);
                    if w.play >= 0 { let p = &all[w.side][w.play as usize]; match (0..4).find(|&k| live(k) && name(o[s::H_HAND_CARD + k]) == p.name) { Some(k) if can >> k & 1 == 1 => { slot = k; let (x, y) = if w.side == 0 { (p.x, p.y) } else { (18000 - p.x, 32000 - p.y) }; tile = (y / 1000).clamp(0, 31) * 18 + (x / 1000).clamp(0, 17) } _ => { if t + 1 < w.upto { again.push(Want { t: t + 1, ..w }) } continue } } }
                    else if can == 0 { continue }
                    let mut b: Vec<u8> = Vec::with_capacity(160); let p16 = |b: &mut Vec<u8>, v: i32| b.extend_from_slice(&(v.clamp(0, 65535) as u16).to_le_bytes());
                    b.extend_from_slice(&id.to_le_bytes()); b.extend_from_slice(&0u32.to_le_bytes()); p16(&mut b, t); b.push(0); b.push(w.side as u8); b.push((w.play >= 0) as u8); b.push(slot as u8); p16(&mut b, tile); b.push(if w.play >= 0 { (w.upto - t) as u8 } else { w.d as u8 }); b.push(0); b.push(0); b.push(lg); // 0..20: 18 качество? см. ниже
                    b.push(pw.min(255) as u8); b.push(can); // 20 21
                    for k in 0..4 { p16(&mut b, if live(k) { o[s::H_HAND_CARD + k] } else { 65535 }) } // 22..30
                    for k in 0..4 { b.push(o[s::H_HAND_COST + k].clamp(0, 15) as u8 | (o[s::H_HAND_FORM + k].clamp(0, 3) as u8) << 4) } // 30..34
                    p16(&mut b, o[s::H_NEXT_CARD]); for k in 1..4 { p16(&mut b, o[s::H_QUEUE + k]) } // 34..42
                    p16(&mut b, free / 10); p16(&mut b, o[s::H_ENEMY_ELIXIR] / 10); b.push(o[s::H_CROWNS] as u8); b.push(o[s::H_CROWNS_ENEMY] as u8); // 42..48
                    for k in 0..6 { let m = o[s::H_TOWERS + k * 2 + 1].max(1); b.push((o[s::H_TOWERS + k * 2].max(0) as i64 * 255 / m as i64) as u8) } // 48..54
                    let mut way: Vec<(i32, i32, i32)> = (0..o[s::H_PENDING_COUNT].clamp(0, s::PENDING_ROWS as i32) as usize).map(|r| { let a = s::H_PENDING + r * s::PENDING_INTS as usize; (o[a], o[a + 1], o[a + 2]) }).collect();
                    for p in &pend { let (x, y) = if w.side == 0 { (p.x, p.y) } else { (18000 - p.x, 32000 - p.y) }; way.push((shared.vocabulary.id(&p.name), x, y)) } let way = &way[way.len().saturating_sub(3)..];
                    let put = |b: &mut Vec<u8>, k: usize| match way.get(k) { Some(&(c, x, y)) if c >= 0 => { b.extend_from_slice(&(c as u16).to_le_bytes()); b.push((x / 100).clamp(0, 255) as u8); b.push((y / 200).clamp(0, 255) as u8) } _ => b.extend_from_slice(&[255, 255, 0, 0]) };
                    put(&mut b, 0); put(&mut b, 1); // 54..62
                    for k in 0..8 { let c = o[s::H_ENEMY_SEEN + k]; p16(&mut b, if c < 0 { 65535 } else { c }) } // 62..78
                    for k in 0..6 { let e = s::H_ENEMY_PLAYS + k * s::ENEMY_PLAY_INTS as usize; let c = o[e]; if c < 0 { p16(&mut b, 65535); b.extend_from_slice(&[0, 0, 0]) } else { p16(&mut b, c); b.push((o[e + 3] / 5).clamp(0, 255) as u8); b.push((o[e + 4] / 100).clamp(0, 255) as u8); b.push((o[e + 5] / 200).clamp(0, 255) as u8) } } 
                    put(&mut b, 2); // 78..108, 108..112
                    let cnt = o[s::H_ENTITY_COUNT].clamp(0, s::MAX_ENTITIES as i32) as usize; let mut e: Vec<u8> = Vec::with_capacity(cnt * 10); let mut m = 0;
                    for i in 0..cnt { let v = &o[s::HEADER_INTS + i * s::ENTITY_INTS..]; if v[s::E_KIND] == s::KIND_TOWER { continue } if m >= 80 { break } m += 1;
                        p16(&mut e, v[s::E_ROW]); let hp = if v[s::E_HP] < 0 || v[s::E_MAX_HP] <= 0 { 255 } else { (v[s::E_HP] as i64 * 255 / v[s::E_MAX_HP] as i64).clamp(1, 255) as i32 };
                        e.push(v[s::E_KIND] as u8 | (v[s::E_SIDE] as u8) << 3 | ((v[s::E_SHIELD] != 0) as u8) << 4 | ((v[s::E_DEPLOY_MS] > 0) as u8) << 5 | ((v[s::E_FLAGS] >> 1 & 3 != 0) as u8) << 6); e.push(hp as u8); p16(&mut e, v[s::E_X]); p16(&mut e, v[s::E_Y]); e.push((v[s::E_DX] / 10 + 128).clamp(0, 255) as u8); e.push((v[s::E_TIME_LEFT_MS] / 100).clamp(0, 255) as u8) }
                    b[10] = m; b.resize(160, 0); rows.push((b, e, t, w.side)); }
                for w in again { let at = want.iter().position(|x| x.t > w.t).unwrap_or(want.len()); want.insert(at, w) }
                env.begin_decision(); 
                for k in 0..2 { while let Some(p) = q[k].front().cloned() { if t < p.t { break }
                    if p.ability { if seen != t { env.look(&mut buf.out()); seen = t } let f = (0..2).find(|j| buf.mask(k as i32)[(s::ACTIONS - 2 + j) as usize] != 0); if let Some(j) = f { let o = buf.out(); env.apply(&o, k as i32, s::ACTIONS - 2 + j); q[k].pop_front(); } else if t - p.t > 30 { q[k].pop_front(); } break }
                    let mut ok = false; if let Some(j) = env.hand_card(k as i32, &p.name) { let n = env.next_command_name(); if let Ok(g) = env.give_play(k as i32, j, p.x, p.y, &n) { ok = g.given() } }
                    if ok { placed += 1; late += (t - p.t) as i64; q[k].pop_front(); } else if t - p.t > 60 { lost += 1; broke[k] = broke[k].min(p.t); q[k].pop_front(); } else { break } } }
                env.advance(); env.settle();
            } });
        if fault::caught(|| env.look(&mut buf.out())).is_err() { writeln!(tf, "{id} 0 паника")?; env = LadderEnv::new(shared.clone()); continue } let o = buf.seat(0); let end = [0, 1].map(|k| o[s::H_CROWNS + k]); let got: Vec<i32> = (0..6).map(|k| o[s::H_TOWERS + 2 * k]).collect();
        let near = { let p = |a: i32, b: i32, c: i32, d: i32| { let (x, y) = (a.min(b), a.max(b)); let (z, w) = (c.min(d), c.max(d)); (x - z).abs().max((y - w).abs()) }; p(got[1], got[2], hp[1], hp[2]).max(p(got[4], got[5], hp[4], hp[5])) };
        let q = if run.is_err() || env.fault().is_some() { 0 } else if end == cr { if near <= 400 { 3 } else { 2 } } else if (end[0] - end[1]).signum() == (cr[0] - cr[1]).signum() { 1 } else { 0 };
        let bad = broke[0].min(broke[1]); let mut kept = 0;
        for (mut b, e, t, side) in rows { if t > bad { continue } let m = b[10] as u32; b[4..8].copy_from_slice(&eoff.to_le_bytes()); eoff += m; let d = if side == 0 { cr[0] - cr[1] } else { cr[1] - cr[0] }; b[17] = (d + 4) as u8; b[18] = q; hf.write_all(&b)?; ef.write_all(&e)?; kept += 1 }
        writeln!(tf, "{id} {q} {} {} {} {placed} {lost} {late} {kept} {near} {}", end[0], end[1], env.tick(), env.fault().map(|f| format!("{f:?}").replace(' ', "_").chars().take(200).collect::<String>()).unwrap_or("-".into()))?;
    }
    Ok(())
}
