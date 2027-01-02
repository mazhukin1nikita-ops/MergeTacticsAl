//! Сеть игрока: признаки → 160 → 128 → ходы и оценка положения. Своя реализация: прямой проход, градиент PPO, Adam.
use crate::feat::N;
use crate::Rng;
use std::io::{Read, Write};
pub const H1: usize = 160;
pub const H2: usize = 128;

#[derive(Clone)]
pub struct Net { pub a: usize, pub w: Vec<f32> }
/// Раскладка весов: вход×H1, сдвиги H1, H1×H2, сдвиги H2, H2×(ходы+1), сдвиги.
pub struct Lay { w1: usize, b1: usize, w2: usize, b2: usize, w3: usize, b3: usize, n: usize }
pub fn lay(a: usize) -> Lay { let w1 = 0; let b1 = w1 + N * H1; let w2 = b1 + H1; let b2 = w2 + H1 * H2; let w3 = b2 + H2; let b3 = w3 + H2 * (a + 1); Lay { w1, b1, w2, b2, w3, b3, n: b3 + a + 1 } }
#[derive(Default, Clone)]
pub struct Run { pub h1: Vec<f32>, pub h2: Vec<f32>, pub o: Vec<f32> }
#[inline] fn axpy(y: &mut [f32], k: f32, x: &[f32]) { for (a, b) in y.iter_mut().zip(x) { *a += k * b } }
impl Net {
    pub fn new(a: usize, r: &mut Rng) -> Self { let l = lay(a); let mut w = vec![0.0; l.n]; let s1 = (2.0 / 40.0f32).sqrt() * 0.7; let s2 = (2.0 / H1 as f32).sqrt(); for v in &mut w[l.w1..l.b1] { *v = r.gauss() * s1 } for v in &mut w[l.w2..l.b2] { *v = r.gauss() * s2 } for v in &mut w[l.w3..l.b3] { *v = r.gauss() * 0.01 } Net { a, w } }
    pub fn run(&self, f: &[f32], r: &mut Run) { let l = lay(self.a); let w = &self.w; r.h1.clear(); r.h1.extend_from_slice(&w[l.b1..l.b1 + H1]);
        for (i, &v) in f.iter().enumerate() { if v != 0.0 { axpy(&mut r.h1, v, &w[l.w1 + i * H1..l.w1 + (i + 1) * H1]) } } for v in &mut r.h1 { if *v < 0.0 { *v = 0.0 } }
        r.h2.clear(); r.h2.extend_from_slice(&w[l.b2..l.b2 + H2]); for (i, &v) in r.h1.iter().enumerate() { if v != 0.0 { axpy(&mut r.h2, v, &w[l.w2 + i * H2..l.w2 + (i + 1) * H2]) } } for v in &mut r.h2 { if *v < 0.0 { *v = 0.0 } }
        let k = self.a + 1; r.o.clear(); r.o.extend_from_slice(&w[l.b3..l.b3 + k]); for (i, &v) in r.h2.iter().enumerate() { if v != 0.0 { axpy(&mut r.o, v, &w[l.w3 + i * k..l.w3 + (i + 1) * k]) } } }
    /// Градиент по весам: `d` — производная потерь по выходам последнего прогона.
    pub fn back(&self, f: &[f32], r: &Run, d: &[f32], g: &mut [f32], e2: &mut [f32], e1: &mut [f32]) { let l = lay(self.a); let w = &self.w; let k = self.a + 1;
        for i in 0..H2 { let v = r.h2[i]; if v != 0.0 { axpy(&mut g[l.w3 + i * k..l.w3 + (i + 1) * k], v, d); e2[i] = w[l.w3 + i * k..l.w3 + (i + 1) * k].iter().zip(d).map(|(a, b)| a * b).sum() } else { e2[i] = 0.0 } } axpy(&mut g[l.b3..l.b3 + k], 1.0, d);
        for i in 0..H1 { let v = r.h1[i]; if v != 0.0 { axpy(&mut g[l.w2 + i * H2..l.w2 + (i + 1) * H2], v, e2); e1[i] = w[l.w2 + i * H2..l.w2 + (i + 1) * H2].iter().zip(e2.iter()).map(|(a, b)| a * b).sum() } else { e1[i] = 0.0 } } axpy(&mut g[l.b2..l.b2 + H2], 1.0, e2);
        for (i, &v) in f.iter().enumerate() { if v != 0.0 { axpy(&mut g[l.w1 + i * H1..l.w1 + (i + 1) * H1], v, e1) } } axpy(&mut g[l.b1..l.b1 + H1], 1.0, e1); }
    pub fn save(&self, p: &str) { let mut b = Vec::with_capacity(self.w.len() * 4 + 16); for v in [0x4D41_4843u32, N as u32, self.a as u32, self.w.len() as u32] { b.extend_from_slice(&v.to_le_bytes()) } for v in &self.w { b.extend_from_slice(&v.to_le_bytes()) } let t = format!("{p}.part"); std::fs::File::create(&t).unwrap().write_all(&b).unwrap(); std::fs::rename(t, p).unwrap() }
    pub fn load(p: &str) -> Option<Self> { let mut b = vec![]; std::fs::File::open(p).ok()?.read_to_end(&mut b).ok()?; let u = |i: usize| u32::from_le_bytes(b[i * 4..i * 4 + 4].try_into().unwrap()); if u(0) != 0x4D41_4843 || u(1) as usize != N || b.len() != 16 + 4 * u(3) as usize { return None } Some(Net { a: u(2) as usize, w: b[16..].chunks_exact(4).map(|c| f32::from_le_bytes(c.try_into().unwrap())).collect() }) }
}
/// Вероятности разрешённых ходов: `open` — их номера.
pub fn softmax(o: &[f32], open: &[u16], p: &mut Vec<f32>) { let m = open.iter().map(|&i| o[i as usize]).fold(f32::MIN, f32::max); p.clear(); let mut s = 0.0; for &i in open { let v = (o[i as usize] - m).exp(); p.push(v); s += v } for v in p.iter_mut() { *v /= s } }

/// Одно решение для учёбы.
pub struct Step { pub f: Vec<f32>, pub open: Vec<u16>, pub pick: usize, pub lp: f32, pub v: f32, pub adv: f32, pub ret: f32 }
impl Step { /** Вес примера при повторении за учителем: лежит в adv, 0 — обычный. */ pub fn w(&self) -> f32 { if self.adv > 0.0 { self.adv } else { 1.0 } } }
#[derive(Clone)]
pub struct Adam { m: Vec<f32>, v: Vec<f32>, pub t: i32 }
impl Adam { pub fn new(n: usize) -> Self { Adam { m: vec![0.0; n], v: vec![0.0; n], t: 0 } }
    pub fn step(&mut self, w: &mut [f32], g: &[f32], lr: f32) { self.t += 1; let (a, b) = (1.0 - 0.9f32.powi(self.t), 1.0 - 0.999f32.powi(self.t)); for i in 0..w.len() { let d = g[i]; self.m[i] = 0.9 * self.m[i] + 0.1 * d; self.v[i] = 0.999 * self.v[i] + 0.001 * d * d; w[i] -= lr * (self.m[i] / a) / ((self.v[i] / b).sqrt() + 1e-5) } } }
pub struct Hyper { pub lr: f32, pub clip: f32, pub ent: f32, pub vf: f32, pub epochs: usize, pub batch: usize }
/// Круг PPO на двух потоках. Возвращает среднюю энтропию, сдвиг политики и ошибку оценки.
pub fn ppo(net: &mut Net, ad: &mut Adam, d: &[Step], h: &Hyper, r: &mut Rng) -> [f32; 3] {
    let n = d.len(); let mut ix: Vec<usize> = (0..n).collect(); let mut st = [0.0f32; 3]; let mut cnt = 0.0; let (m, s) = { let m = d.iter().map(|x| x.adv).sum::<f32>() / n as f32; (m, (d.iter().map(|x| (x.adv - m).powi(2)).sum::<f32>() / n as f32).sqrt() + 1e-6) };
    for _ in 0..h.epochs { for i in (1..n).rev() { ix.swap(i, r.below(i + 1)) }
        for mb in ix.chunks(h.batch) { if mb.len() < h.batch / 2 { continue } let nn = &*net; let half = mb.len().div_ceil(2);
            let res: Vec<(Vec<f32>, [f32; 3])> = std::thread::scope(|sc| { let hs: Vec<_> = mb.chunks(half).map(|c| sc.spawn(move || { let mut g = vec![0.0; nn.w.len()]; let mut st = [0.0f32; 3]; let mut run = Run::default(); let (mut e2, mut e1) = (vec![0.0; H2], vec![0.0; H1]); let mut dv = vec![0.0; nn.a + 1]; let mut p = vec![]; let k = 1.0 / mb.len() as f32;
                for &i in c { let x = &d[i]; nn.run(&x.f, &mut run); softmax(&run.o, &x.open, &mut p); let lp = p[x.pick].max(1e-9).ln(); let ratio = (lp - x.lp).exp(); let adv = (x.adv - m) / s; let cl = ratio.clamp(1.0 - h.clip, 1.0 + h.clip);
                    let on = ratio * adv <= cl * adv; let ent: f32 = -p.iter().map(|&q| if q > 1e-9 { q * q.ln() } else { 0.0 }).sum::<f32>(); dv.fill(0.0);
                    // Потери: −выгода·доля − ent·энтропия + vf·(оценка − итог)²/2.
                    for (j, &a) in x.open.iter().enumerate() { let q = p[j]; let mut t = 0.0; if on { t -= adv * ratio * ((j == x.pick) as i32 as f32 - q) } if q > 1e-9 { t += h.ent * q * (q.ln() + ent) } dv[a as usize] = t * k }
                    let v = run.o[nn.a]; dv[nn.a] = h.vf * (v - x.ret) * k; nn.back(&x.f, &run, &dv, &mut g, &mut e2, &mut e1); st[0] += ent; st[1] += x.lp - lp; st[2] += (v - x.ret).powi(2) } (g, st) })).collect(); hs.into_iter().map(|h| h.join().unwrap()).collect() });
            let mut it = res.into_iter(); let (mut g, a) = it.next().unwrap(); for (q, b) in std::iter::once(a).map(|a| (None, a)).chain(it.map(|(g, b)| (Some(g), b))) { if let Some(q) = q { for (x, y) in g.iter_mut().zip(&q) { *x += y } } for i in 0..3 { st[i] += b[i] } } cnt += mb.len() as f32;
            let norm = g.iter().map(|v| v * v).sum::<f32>().sqrt(); if norm > 0.5 { let k = 0.5 / norm; for v in &mut g { *v *= k } } ad.step(&mut net.w, &g, h.lr) } }
    st.map(|v| v / cnt.max(1.0)) }

/// Повторение за учителем: перекрёстная энтропия хода и ошибка оценки. Возвращает потери, долю совпавших ходов (без ожиданий) и ошибку оценки.
pub fn copy(net: &mut Net, ad: &mut Adam, d: &[Step], lr: f32, batch: usize, r: &mut Rng) -> [f32; 3] {
    let n = d.len(); let mut ix: Vec<usize> = (0..n).collect(); for i in (1..n).rev() { ix.swap(i, r.below(i + 1)) } let mut st = [0.0f32; 4];
    for mb in ix.chunks(batch) { if mb.len() < batch / 2 { continue } let nn = &*net; let half = mb.len().div_ceil(2);
        let res: Vec<(Vec<f32>, [f32; 4])> = std::thread::scope(|sc| { let hs: Vec<_> = mb.chunks(half).map(|c| sc.spawn(move || { let mut g = vec![0.0; nn.w.len()]; let mut st = [0.0f32; 4]; let mut run = Run::default(); let (mut e2, mut e1) = (vec![0.0; H2], vec![0.0; H1]); let mut dv = vec![0.0; nn.a + 1]; let mut p = vec![]; let k = 1.0 / mb.len() as f32;
            for &i in c { let x = &d[i]; nn.run(&x.f, &mut run); softmax(&run.o, &x.open, &mut p); dv.fill(0.0); for (j, &a) in x.open.iter().enumerate() { dv[a as usize] = (p[j] - (j == x.pick) as i32 as f32) * k * x.w() } let v = run.o[nn.a]; dv[nn.a] = 0.25 * (v - x.ret) * k * x.w(); nn.back(&x.f, &run, &dv, &mut g, &mut e2, &mut e1);
                st[0] -= p[x.pick].max(1e-9).ln(); if x.pick > 0 { st[3] += 1.0; let b = (1..p.len()).max_by(|&a, &b| p[a].total_cmp(&p[b])).unwrap_or(0); st[1] += (b == x.pick) as i32 as f32 } st[2] += (v - x.ret).powi(2) } (g, st) })).collect(); hs.into_iter().map(|h| h.join().unwrap()).collect() });
        let mut g = vec![0.0; net.w.len()]; for (q, b) in &res { for (x, y) in g.iter_mut().zip(q) { *x += y } for i in 0..4 { st[i] += b[i] } } let norm = g.iter().map(|v| v * v).sum::<f32>().sqrt(); if norm > 1.0 { for v in &mut g { *v /= norm } } ad.step(&mut net.w, &g, lr) }
    [st[0] / n as f32, st[1] / st[3].max(1.0), st[2] / n as f32] }
