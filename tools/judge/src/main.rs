//! Судья. Проводит бои в crsim, а решает за игроков другая программа: через стандартный ввод приходят ходы,
//! в стандартный вывод уходит поле глазами каждой стороны. Все числа — с младшего байта.
//!
//! Запуск: judge ПАПКА_ТАБЛИЦ
//! Сразу после запуска: u32 длина и текст: версия таблиц, пустая строка, имена по номерам, пустая строка, имена эффектов.
//! Команды: «R» i32 зерно, 16 имён карт (u8 длина и текст) — новый бой;
//! «F» 36 чисел i32 — облики и уровни для следующих боёв; «K» u8 и «B» u8 — запомнить бой и вернуться к нему; «W» i32 — столько решений оба ждут; «S» i32 ход нижнего, i32 ход верхнего — одно решение.
//! Ответ: u8 состояние (0 — идёт, 1 — кончился, 2 — отказ, дальше u32 и текст), потом f32 награда нижнего,
//! i32 тик и для каждой стороны: i32 чисел, сами числа (заголовок и заполненные строки поля), 2307 байт разрешённых ходов.

use std::io::{self, BufReader, BufWriter, Read, Write};
use std::path::PathBuf;
use std::sync::Arc;

use crsim_env::config::{EnvConfig, SideSetup};
use crsim_env::env::Env;
use crsim_env::ladder::{ResetArgs, Shared};
use crsim_env::schema;
use crsim_tables::battle::data::game_tables::GameTables;

fn int(r: &mut impl Read) -> io::Result<i32> {
    let mut b = [0u8; 4];
    r.read_exact(&mut b)?;
    Ok(i32::from_le_bytes(b))
}

fn text(r: &mut impl Read) -> io::Result<String> {
    let mut n = [0u8; 1];
    r.read_exact(&mut n)?;
    let mut b = vec![0u8; n[0] as usize];
    r.read_exact(&mut b)?;
    String::from_utf8(b).map_err(|e| io::Error::new(io::ErrorKind::InvalidData, e))
}

fn refuse(w: &mut impl Write, why: &str) -> io::Result<()> {
    w.write_all(&[2])?;
    w.write_all(&(why.len() as u32).to_le_bytes())?;
    w.write_all(why.as_bytes())?;
    w.flush()
}

fn show(w: &mut impl Write, env: &Env) -> io::Result<()> {
    if let Some(f) = env.fault() {
        return refuse(w, &format!("{f:?}"));
    }
    w.write_all(&[u8::from(env.done())])?;
    w.write_all(&env.rewards()[0].to_le_bytes())?;
    w.write_all(&env.info()[schema::I_TICK].to_le_bytes())?;
    for seat in 0..2 {
        let o = env.obs(seat);
        let rows = o[schema::H_ENTITY_COUNT].clamp(0, schema::MAX_ENTITIES as i32) as usize;
        let n = schema::HEADER_INTS + rows * schema::ENTITY_INTS;
        w.write_all(&(n as i32).to_le_bytes())?;
        for v in &o[..n] {
            w.write_all(&v.to_le_bytes())?;
        }
        w.write_all(env.mask_of(seat))?;
    }
    w.flush()
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let dir = std::env::args().nth(1).ok_or("нужна папка таблиц")?;
    let tables = Arc::new(GameTables::load(&PathBuf::from(&dir)).map_err(|e| format!("{dir}: {e}"))?);
    let config = EnvConfig::default().without_fault_bundles();
    let shared = Shared::new(tables, config)?;
    let (mut r, mut w) = (BufReader::new(io::stdin().lock()), BufWriter::with_capacity(1 << 17, io::stdout().lock()));
    let v = &shared.vocabulary;
    let hello = format!("{}\n\n{}\n\n{}", v.data_version(), v.names().join("\n"), v.buff_names().join("\n"));
    w.write_all(&(hello.len() as u32).to_le_bytes())?;
    w.write_all(hello.as_bytes())?;
    w.flush()?;
    let mut env = Env::new(shared.clone());
    let mut open = false;
    let mut slots = [Vec::new(), Vec::new()];
    let mut setups = [None, None];
    let mut kept: Vec<Option<(Env, bool)>> = vec![None; 16];
    loop {
        let mut cmd = [0u8; 1];
        if r.read_exact(&mut cmd).is_err() {
            return Ok(());
        }
        match cmd[0] {
            b'R' => {
                let seed = int(&mut r)?;
                let mut decks = [Vec::new(), Vec::new()];
                for deck in &mut decks {
                    for _ in 0..schema::DECK_SIZE {
                        deck.push(text(&mut r)?);
                    }
                }
                let args = ResetArgs { seed, decks, slots: slots.clone(), setups: setups.clone() };
                match env.reset(&args) {
                    Ok(()) => { open = env.fault().is_none(); show(&mut w, &env)? }
                    Err(why) => { open = false; refuse(&mut w, &why)? }
                }
            }
            // Снимок боя: «K» и номер места запоминает, «B» и номер — возвращается к нему.
            b'K' => {
                let mut n = [0u8; 1];
                r.read_exact(&mut n)?;
                kept[n[0] as usize % 16] = Some((env.clone(), open));
            }
            b'B' => {
                let mut n = [0u8; 1];
                r.read_exact(&mut n)?;
                match &kept[n[0] as usize % 16] {
                    Some((e, o)) => { env = e.clone(); open = *o; show(&mut w, &env)? }
                    None => refuse(&mut w, "такого снимка нет")?,
                }
            }
            // «W» и число: столько решений подряд оба ждут, ответ один — в конце.
            b'W' => {
                let n = int(&mut r)?;
                for _ in 0..n {
                    if !open || env.done() {
                        break;
                    }
                    env.step(0, 0);
                    open = env.fault().is_none();
                }
                show(&mut w, &env)?;
            }
            // Облики и уровни для всех следующих боёв: у каждой стороны 8 обликов (1 — эволюция, 2 — герой), 8 уровней карт, уровень короля и уровень башен.
            b'F' => {
                for side in 0..2 {
                    let mut v = Vec::new();
                    for _ in 0..2 * schema::DECK_SIZE + 2 {
                        v.push(int(&mut r)?);
                    }
                    let n = schema::DECK_SIZE as usize;
                    slots[side] = v[..n].to_vec();
                    setups[side] = Some(SideSetup { king_level: v[2 * n], tower_level: v[2 * n + 1], card_levels: v[n..2 * n].to_vec(), ..SideSetup::standard(&EnvConfig::default()) });
                }
            }
            b'S' => {
                let (a, b) = (int(&mut r)?, int(&mut r)?);
                if !open || env.done() {
                    refuse(&mut w, "бой не идёт")?;
                    continue;
                }
                env.step(a, b);
                open = env.fault().is_none();
                show(&mut w, &env)?;
            }
            other => return Err(format!("неизвестная команда {other}").into()),
        }
    }
}
