//! Войска и карты: признаки из приложения (units.txt), номера — из симулятора. Колоды лиги.
use std::collections::HashMap;
use crsim_env::ladder::Shared;

#[derive(Clone, Copy, Debug)]
pub struct UDef { pub worth: f32, pub hp: f32, pub speed: f32, pub range: f32, pub fly: bool, pub air: bool, pub tank: bool, pub building: bool, pub aoe: f32, pub class: usize }
/// Разряд войска: 0 — идёт только на здания, 1 — ближний бой, 2 — стрелок, 3 — летает, 4 — мелочь, 5 — здание.
fn class(u: &UDef) -> usize { if u.building { 5 } else if u.fly { 3 } else if u.tank { 0 } else if u.worth < 0.9 { 4 } else if u.range > 2.0 { 2 } else { 1 } }
#[derive(Clone, Debug)]
pub struct CDef { pub id: i32, pub name: String, pub cost: f32, pub kind: u8, pub unit: Option<UDef>, pub n: i32, pub dmg: f32, pub r: f32, pub any: bool }
pub struct Book { pub units: Vec<Option<UDef>>, pub cards: HashMap<i32, CDef>, pub names: Vec<String> }
impl Book {
    pub fn load(sh: &Shared, path: &str) -> Self {
        let names: Vec<String> = sh.vocabulary.names().to_vec(); let ix: HashMap<&str, usize> = names.iter().enumerate().map(|(i, n)| (n.as_str(), i)).collect();
        let text = std::fs::read_to_string(path).expect("units.txt"); let mut units = vec![None; names.len()]; let mut by = HashMap::new(); let mut cards = HashMap::new();
        for l in text.lines() { let z: Vec<&str> = l.split(' ').collect(); let f = |i: usize| z[i].parse::<f32>().unwrap(); match z[0] {
            "U" => { let mut u = UDef { worth: f(3), hp: f(4), speed: f(5), range: f(6), fly: z[7] == "1", air: z[8] == "1", tank: z[9] == "1", building: z[10] == "1", aoe: f(11), class: 0 }; u.class = class(&u); let Some(&i) = ix.get(z[1]) else { eprintln!("нет войска {l}"); continue }; units[i] = Some(u); by.insert(z[2].to_owned(), u); }
            "C" => { let Some(&i) = ix.get(z[1]) else { eprintln!("нет карты {l}"); continue }; let id = i as i32; cards.insert(id, CDef { id, name: z[1].to_owned(), cost: f(3), kind: z[4].parse().unwrap(), unit: by.get(z[5]).copied(), n: z[6].parse().unwrap(), dmg: f(7), r: f(8), any: z[9] == "1" }); }
            _ => {} } }
        Book { units, cards, names }
    }
    pub fn card(&self, id: i32) -> Option<&CDef> { self.cards.get(&id) }
}

/// Колода бота: порядок карт здесь — порядок карт у сети.
pub const HOG: &str = "HogRider Musketeer:2 IceGolemite IceSpirits Skeletons:1 Knight:1 Fireball Log";
/// Колоды для учёбы: четыре колоды тренера (по записям) и восемь обычных.
pub const TRAIN: [(&str, &str); 12] = [
    ("Тренер А", "RoyalHogs:1 GiantSkeleton MegaKnight Valkyrie Witch Firecracker Bats SkeletonArmy"),
    ("Тренер Б", "RoyalGiant Firecracker SkeletonArmy Wizard:1 MegaKnight MiniPekka Valkyrie Fireball"),
    ("Тренер В", "Xbow Tesla Archer Knight Skeletons ElectroSpirit Fireball Log"),
    ("Тренер Г", "GoblinBarrel GoblinGang IceSpirits InfernoTower Knight Princess Log Rocket"),
    ("Гигант", "Giant DarkWitch MiniPekka Musketeer Minions Zap Fireball Skeletons"),
    ("ПЕККА у моста", "Pekka BattleRam Assassin Ghost ElectroWizard EliteArcher Fireball Zap"),
    ("Голем", "Golem DarkWitch BabyDragon RageBarbarian MegaMinion Skeletons Lightning BarbLog"),
    ("Гончая", "LavaHound Balloon MegaMinion SkeletonDragons Tombstone SkeletonWarriors Fireball Arrows"),
    ("Мегарыцарь", "MegaKnight Wallbreakers Bats GoblinGang Assassin Miner Zap InfernoDragon"),
    ("Кабаны", "RoyalHogs RoyalRecruits Firecracker DartBarrell MiniSparkys Earthquake BarbLog GoblinCage"),
    ("Шахтёр", "Miner Poison Valkyrie Musketeer Cannon Skeletons IceSpirits Log"),
    ("Хог с Пушкой", "HogRider Musketeer IceGolemite IceSpirits Skeletons Cannon Fireball Log"),
];
/// Колоды для экзамена: в учёбе их нет.
pub const EXAM: [(&str, &str); 8] = [
    ("Королевский гигант", "RoyalGiant Fisherman Hunter ElectroSpirit Skeletons Fireball Log Ghost"),
    ("Кладбище", "Graveyard Poison Knight IceWizard Tombstone BabyDragon BarbLog Tornado"),
    ("Три мушкетёра", "ThreeMusketeers IceGolemite Ghost Miner Bats MegaMinion Zap Skeletons"),
    ("Спарки", "ZapMachine Giant MiniPekka ElectroWizard Bats Zap Fireball Goblins"),
    ("Варвары", "AngryBarbarians Valkyrie Musketeer GoblinBarrel Minions Zap Fireball Tesla"),
    ("Принц", "Prince DarkPrince Giant MegaMinion Archer Zap Fireball Skeletons"),
    ("Шар", "Balloon RageBarbarian IceGolemite MegaMinion Musketeer BombTower Snowball Skeletons"),
    ("Хог-землетрясение", "HogRider Firecracker Skeletons IceSpirits Valkyrie Cannon Earthquake Log"),
];
