KuzyaRegions — приват по мишени (Paper 1.21.6, Java 21)

=== КАК СОБРАТЬ ПЛАГИН (.jar) ===
Вариант 1 (без установки программ, через GitHub):
  1. Зарегистрируйся на github.com, создай новый репозиторий (New repository).
  2. Загрузи в него ВСЕ файлы из этой папки (кнопка Add file -> Upload files),
     включая папку .github (если не загрузилась — создай файл
     .github/workflows/build.yml и вставь содержимое из архива).
  3. Вкладка Actions -> Build plugin -> дождись зелёной галочки.
  4. Внутри запуска, внизу, в Artifacts скачай KuzyaRegions — там KuzyaRegions.jar.
Вариант 2 (локально): установи JDK 21 и Maven, в папке проекта выполни: mvn package
  Готовый файл: target/KuzyaRegions.jar

Готовый jar клади в папку plugins сервера.

=== УСТАНОВКА ===
1. ВАЖНО: удали WorldGuard и WorldEdit (если стоят) — у WorldGuard тоже есть команда /region,
   она будет конфликтовать. Защиту спавна делает этот плагин (config.yml: spawn-protection-radius).
2. Положи KuzyaRegions.jar в plugins, перезапусти сервер.
3. Выдай права группам в LuckPerms (команды в файле roles_commands.txt).
4. Настройки размеров — plugins/KuzyaRegions/config.yml. Данные регионов — regions.yml.

=== ПРАВА ===
region.tier.vip      — группа VIP (радиус 40)
region.tier.premium  — Premium (радиус 50, закрытие входа, /polet)
region.tier.kuzya    — КУЗЯ (радиус 75, мобы/урон/голод/день, /neuyaz)
region.staff         — Admin/Helper/Moderator (радиус 75)
region.bypass        — игнорирует чужие приваты и спавн, управляет любыми регионами (у Admin через *)
Без прав — базовая группа «Игрок» (радиус 30).

=== КОМАНДЫ ===
/region               — получить мишень
/region help | info | menu | add <ник> | remove <ник> | delete
/polet                — полёт в своём регионе (Premium и выше)
/neuyaz               — неуязвимость в своём регионе (КУЗЯ)
/region admin delete <ник> | tp <ник>  (region.bypass)
