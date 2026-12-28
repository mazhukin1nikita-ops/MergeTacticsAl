# Судья
Программа `judge` проводит бои в симуляторе [crsim](https://github.com/Hexay/crsim) (автор Hexay, Apache-2.0, коммит 0a777f5) и отдаёт поле нашему ИИ через стандартный ввод и вывод.
crsim — порт на Rust проекта [crforge](https://github.com/voonhous/crforge) (Java, Apache-2.0).

- Сборка: `cargo build --release --manifest-path tools/judge/Cargo.toml`
- Запуск: `judge ПАПКА_ТАБЛИЦ`

Таблицы карт в проект не кладём: это данные Supercell. Облачное обучение (`.github/workflows/lab.yml`) скачивает их на время запуска. Недоступны — обучение идёт на нашем симуляторе.
