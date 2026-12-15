const changelogHistory = [
      {
        version: 'v3.2.15',
        build: '#08',
        latest: true,
        dateRu: '10 дек 2026',
        dateEn: '10 Dec 2026',
        commit: 'main',
        summaryRu: 'Обновлённый Target HUD, Sky Shader и название Offline',
        summaryEn: 'Updated Target HUD, Sky Shader and Offline branding',
        items: [
          {
            type: 'chg',
            ru: '<strong>Target HUD</strong>: увеличены карточка и аватар, обновлены скругления и полоса здоровья.',
            en: '<strong>Target HUD</strong>: enlarged the card and avatar, updated corner rounding and health bar.'
          },
          {
            type: 'add',
            ru: '<strong>Sky Shader</strong>: добавлено анимированное небо; при включении модуля облака скрываются.',
            en: '<strong>Sky Shader</strong>: added animated skies; clouds are hidden while the module is enabled.'
          },
          {
            type: 'chg',
            ru: '<strong>Offline</strong>: обновлены имя JAR, страница авторизации и название лаунчера.',
            en: '<strong>Offline</strong>: updated the JAR name, authentication page and launcher branding.'
          }
        ]
      },
      {
        version: 'v3.1.18',
        build: '#07',
        latest: false,
        dateRu: '10 дек 2026',
        dateEn: '10 Dec 2026',
        commit: 'v3.1.18',
        summaryRu: 'Sky Shader: анимированное небо Galaxy, Sunset и Aurora с собственными панорамами',
        summaryEn: 'Sky Shader: animated Galaxy, Sunset and Aurora skies with custom panoramas',
        items: [
          {
            type: 'add',
            ru: '<strong>Sky Shader (<code>Render → Sky Shader</code>)</strong>: заменяет небо Оверворлда на анимированную панораму. Режимы <code>Galaxy</code>, <code>Sunset</code> и <code>Aurora</code>, ползунки скорости, поворота, яркости и прозрачности.',
            en: '<strong>Sky Shader (<code>Render → Sky Shader</code>)</strong>: replaces the overworld sky with an animated panorama. Modes <code>Galaxy</code>, <code>Sunset</code> and <code>Aurora</code>, with speed, rotation, brightness and opacity sliders.'
          },
          {
            type: 'add',
            ru: '<strong>Собственные текстуры</strong>: три бесшовные equirectangular-панорамы (1024×512) сгенерированы процедурно и лежат в ресурсах клиента — без внешних зависимостей и лицензионных ограничений.',
            en: '<strong>Custom textures</strong>: three seamless 1024×512 equirectangular panoramas generated procedurally and shipped with the client — no external dependencies or licensing strings.'
          },
          {
            type: 'chg',
            ru: '<strong>Аккуратное наложение</strong>: пасс рисуется после мира и маскируется по буферу глубины, поэтому блоки, вода и облака остаются нетронутыми, а солнце и луна уступают место панораме. Работает на NVIDIA, AMD и Intel.',
            en: '<strong>Clean compositing</strong>: the pass runs after the world and is masked by the depth buffer, so blocks, water and clouds stay untouched while the sun and moon give way to the panorama. Works on NVIDIA, AMD and Intel.'
          }
        ]
      },
      {
        version: 'v3.1.17',
        build: '#06',
        latest: false,
        dateRu: '10 дек 2026',
        dateEn: '10 Dec 2026',
        commit: 'v3.1.17',
        summaryRu: 'Фикс шейдеров: убран BOM, главное меню и ClickGUI снова работают на AMD и Intel',
        summaryEn: 'Shader fix: stripped BOM, main menu and ClickGUI render on AMD and Intel again',
        items: [
          {
            type: 'chg',
            ru: '<strong>Фикс компиляции шейдеров</strong>: из всех <code>.vsh</code>/<code>.fsh</code>/<code>.glsl</code> удалён UTF-8 BOM. AMD Radeon (и строгие GL 3.3 драйверы) падали с <code>0:2: unexpected token</code> на <code>catalyst:core/rect/texture_rect</code>, из-за чего не собирался пайплайн и не показывалось кастомное меню.',
            en: '<strong>Shader compile fix</strong>: removed the UTF-8 BOM from every <code>.vsh</code>/<code>.fsh</code>/<code>.glsl</code> source. AMD Radeon (and strict GL 3.3 drivers) failed with <code>0:2: unexpected token</code> on <code>catalyst:core/rect/texture_rect</code>, breaking the pipeline and hiding the custom menu.'
          },
          {
            type: 'chg',
            ru: '<strong>Совместимость</strong>: шейдеры теперь грузятся одинаково на NVIDIA, AMD и Intel; ванильные пайплайны <code>minecraft:core/gui</code> больше не отваливаются вместе с ресурспаком.',
            en: '<strong>Compatibility</strong>: shaders now load identically on NVIDIA, AMD, and Intel; vanilla <code>minecraft:core/gui</code> pipelines no longer fail with the resource reload.'
          }
        ]
      },
      {
        version: 'v3.1.16',
        build: '#05',
        latest: false,
        dateRu: '10 дек 2026',
        dateEn: '10 Dec 2026',
        commit: 'v3.1.16',
        summaryRu: 'Ребренд в Offline, монохромная палитра и новый режим наводки Spooky Time',
        summaryEn: 'Offline rebrand, monochrome palette & new Spooky Time aim mode',
        items: [
          {
            type: 'chg',
            ru: '<strong>Ребренд Catalyst → Offline</strong>: новое имя клиента в меню, watermark, заголовке окна лоадера и на сайте; обновлённые иконки и кнопка <code>Offline GUI</code>.',
            en: '<strong>Catalyst → Offline rebrand</strong>: new client name across the menu, watermark, loader window, and website; refreshed icons and <code>Offline GUI</code> button.'
          },
          {
            type: 'chg',
            ru: '<strong>Монохромная палитра</strong>: графитовые темы лоадера, серый акцент сайта и тематический градиент логотипа в меню и watermark.',
            en: '<strong>Monochrome palette</strong>: graphite loader themes, gray site accent, and theme-gradient logo in the main menu and watermark.'
          },
          {
            type: 'add',
            ru: '<strong>Aura → <code>Spooky Time</code></strong>: новый режим наводки на основе угловых скоростей с расширенным edge-мультипоинтом и гейтом критов; <code>Snap on stop</code> по умолчанию выключен.',
            en: '<strong>Aura → <code>Spooky Time</code></strong>: new velocity-based aim mode with a wider edge multipoint grid and crit gating; <code>Snap on stop</code> now defaults to off.'
          },
          {
            type: 'chg',
            ru: '<strong>Лоадер</strong>: сборка переименована в <code>offline-loader.exe</code>, обновлена иконка и подписи скачивания/запуска.',
            en: '<strong>Loader</strong>: build renamed to <code>offline-loader.exe</code>, updated icon and download/launch labels.'
          }
        ]
      },
      {
        version: 'v3.1.15',
        build: '#04',
        latest: false,
        dateRu: '08 дек 2026',
        dateEn: '08 Dec 2026',
        commit: 'v3.1.15',
        summaryRu: 'Roulette, перегон Elytra Target, свап нагрудника/элитр в Air Stuck и фиксы Criticals',
        summaryEn: 'Roulette, Elytra Target overtake, Air Stuck chestplate/elytra swap & Criticals fixes',
        items: [
          {
            type: 'add',
            ru: '<strong>Roulette (<code>Other -> Roulette</code>)</strong>: модуль-рулетка с настраиваемым шансом (по умолчанию 50% закрывает игру / 50% оставляет открытой).',
            en: '<strong>Roulette (<code>Other -> Roulette</code>)</strong>: 50/50 russian roulette module with configurable close chance.'
          },
          {
            type: 'add',
            ru: '<strong>Elytra Target — перегон и Auto Firework</strong>: предсказание скорости <code>Simple</code>/<code>Physics</code> по дельте позиции, перегон (<code>Overtake</code>) со снапом в хитбокс (<code>Hit snap range</code>), <code>Free look</code> и авто-фейерверки.',
            en: '<strong>Elytra Target — Overtake &amp; Auto Firework</strong>: delta-velocity <code>Simple</code>/<code>Physics</code> prediction, flight overtake with attack-tick hitbox snap, <code>Free look</code>, and auto fireworks.'
          },
          {
            type: 'add',
            ru: '<strong>Air Stuck — свап нагрудник ↔ элитры и фикс флагов</strong>: настройки <code>Swap chestplate</code> (<code>Elytra -> Chest</code> / <code>Always</code>) и <code>Auto glide</code>, исправлены флаги после выключения (<code>BadPacketsR</code>/<code>NegativeTimer</code>/<code>Simulation</code>) и криты в воздухе.',
            en: '<strong>Air Stuck — Chestplate/Elytra Swap &amp; Flag Fix</strong>: added <code>Swap chestplate</code> (<code>Elytra -> Chest</code> / <code>Always</code>) &amp; <code>Auto glide</code>, fixed disable flags and mid-air criticals.'
          },
          {
            type: 'chg',
            ru: '<strong>Criticals под Grim</strong>: срабатывают только при плавном падении и в паутине (<code>PositionAndOnGround</code> + баланс <code>Timer</code>).',
            en: '<strong>Grim Criticals</strong>: restricted to Slow Falling and Cobweb states using <code>PositionAndOnGround</code> and <code>Timer</code> balancing.'
          }
        ]
      },
      {
        version: 'v3.1.14',
        build: '#03',
        latest: false,
        dateRu: '08 дек 2026',
        dateEn: '08 Dec 2026',
        commit: 'v3.1.14',
        summaryRu: 'View Model в чате, 13 новых Swing-анимаций, 12 тем и 16:9 превью в Media Player',
        summaryEn: 'Chat View Model editor, 13 new Swing animations, 12 themes & 16:9 Media Player preview',
        items: [
          {
            type: 'add',
            ru: '<strong>Переключатель главного меню (<code>Vanilla GUI</code> ↔ <code>Catalyst GUI</code>)</strong>: кнопка в правом верхнем углу возвращает оригинальное меню Minecraft, а кнопка на <code>TitleScreen</code> — клиентское.',
            en: '<strong>Main Menu Switcher (<code>Vanilla GUI</code> ↔ <code>Catalyst GUI</code>)</strong>: top-right button switches between the custom Catalyst menu and vanilla <code>TitleScreen</code>.'
          },
          {
            type: 'add',
            ru: '<strong>View Model — размер и редактор в чате</strong>: настройки <code>Right size</code> / <code>Left size</code>, перемещение руки зажатием ЛКМ и изменение размера колёсиком мыши прямо в чате.',
            en: '<strong>View Model — item size &amp; chat editor</strong>: added <code>Right size</code> / <code>Left size</code> sliders plus LMB drag positioning and mouse wheel scaling directly in chat.'
          },
          {
            type: 'add',
            ru: '<strong>Swing Animation — 13 новых анимаций</strong>: добавлены <code>Swipe</code>, <code>Smooth</code>, <code>Exhibition</code>, <code>Sigma</code>, <code>Astolfo</code>, <code>Bonk</code>, <code>Punch</code>, <code>Twist</code>, <code>Wave</code>, <code>Down</code>, <code>Uppercut</code>, <code>Helicopter</code> и <code>Barrel</code> (всего 20 режимов).',
            en: '<strong>Swing Animation — 13 new modes</strong>: added <code>Swipe</code>, <code>Smooth</code>, <code>Exhibition</code>, <code>Sigma</code>, <code>Astolfo</code>, <code>Bonk</code>, <code>Punch</code>, <code>Twist</code>, <code>Wave</code>, <code>Down</code>, <code>Uppercut</code>, <code>Helicopter</code>, and <code>Barrel</code> (20 modes total).'
          },
          {
            type: 'add',
            ru: '<strong>12 новых встроенных тем</strong>: <code>Emerald</code>, <code>Cyber</code>, <code>Sunset</code>, <code>Amethyst</code>, <code>Sakura</code>, <code>Gold</code>, <code>Mint</code>, <code>Bloodline</code>, <code>Nordic</code>, <code>Toxic</code>, <code>Mocha</code> и <code>Midnight</code> с автоподгрузкой в существующую папку <code>themes/</code>.',
            en: '<strong>12 new built-in themes</strong>: <code>Emerald</code>, <code>Cyber</code>, <code>Sunset</code>, <code>Amethyst</code>, <code>Sakura</code>, <code>Gold</code>, <code>Mint</code>, <code>Bloodline</code>, <code>Nordic</code>, <code>Toxic</code>, <code>Mocha</code>, and <code>Midnight</code> with automatic sync into existing <code>themes/</code> folders.'
          },
          {
            type: 'add',
            ru: '<strong>Media Player — 16:9 превью видео</strong>: широкая карточка превью в стиле YouTube с бейджами статуса/длительности, центр-кропом и починкой подгрузки обложек из браузера.',
            en: '<strong>Media Player — 16:9 video preview</strong>: YouTube-style thumbnail banner with status/duration badges, aspect-safe center crop, and thumbnail race fix.'
          },
          {
            type: 'chg',
            ru: '<strong>Фиксы стабильности и темы Obsidian</strong>: исправлен краш <code>Target Esp</code> (<code>IllegalStateException: Not building!</code>) и контрастность кнопок/текста в теме <code>Obsidian</code>.',
            en: '<strong>Stability &amp; Obsidian theme fixes</strong>: fixed <code>Target Esp</code> <code>BufferBuilder</code> crash and button/text contrast across the <code>Obsidian</code> theme.'
          }
        ]
      },
      {
        version: 'v3.0.14',
        build: '#02',
        latest: false,
        dateRu: '08 дек 2026',
        dateEn: '08 Dec 2026',
        commit: 'v3.0.14',
        summaryRu: 'AirStuck & Criticals (BravoHvH), Grim ротация, TargetESP 2D/3D, Crosshair и Strict UI',
        summaryEn: 'AirStuck & Criticals (BravoHvH), Grim rotation, TargetESP 2D/3D, Crosshair & Strict UI',
        items: [
          {
            type: 'add',
            ru: '<strong>Air Stuck (<code>Movement -> Air Stuck</code>)</strong>: режимы <code>BravoHvH</code> и <code>Packet</code> — заморозка в воздухе с сохранением ротации (<code>Allow rotate</code>) и поддержкой критических ударов в воздухе (<code>Air crits</code>).',
            en: '<strong>Air Stuck (<code>Movement -> Air Stuck</code>)</strong>: <code>BravoHvH</code> and <code>Packet</code> modes — mid-air freeze keeping rotations (<code>Allow rotate</code>) and mid-air critical hits (<code>Air crits</code>).'
          },
          {
            type: 'add',
            ru: '<strong>Criticals (<code>Combat -> Criticals</code>)</strong>: режимы <code>BravoHvH</code>, <code>Grim</code> и <code>Packet</code> с инъекцией <code>1e-6</code> падения перед ударом и интеграцией с <code>Aura</code> и <code>Air Stuck</code>.',
            en: '<strong>Criticals (<code>Combat -> Criticals</code>)</strong>: <code>BravoHvH</code>, <code>Grim</code>, and <code>Packet</code> modes sending pre-attack micro-fall packets integrated with <code>Aura</code> and <code>Air Stuck</code>.'
          },
          {
            type: 'add',
            ru: '<strong>Ротация под Grim (<code>Aura -> Grim</code>)</strong>: нелинейная доводка с ограничением угловой скорости, модуляцией шага, защитой от <code>AimModulo360</code> / <code>ZeroPitch</code> и стабильным мультипоинтом.',
            en: '<strong>GrimAC rotation (<code>Aura -> Grim</code>)</strong>: bounded angular velocity, step modulation, <code>AimModulo360</code> / zero-pitch protection, and stable core multipoint aiming.'
          },
          {
            type: 'add',
            ru: '<strong>Target Esp — 9 новых 3D и 2D режимов</strong>: 3D (<code>Square 3D</code>, <code>Ring</code>, <code>Spiral</code>, <code>Soul</code>, <code>Box 3D</code>, <code>Crystal</code>), 2D (<code>Corners 2D</code>, <code>Marker 2D</code>, <code>Lock 2D</code>) и настройка <code>Hurt color</code>.',
            en: '<strong>Target Esp — 9 new 3D &amp; 2D modes</strong>: 3D (<code>Square 3D</code>, <code>Ring</code>, <code>Spiral</code>, <code>Soul</code>, <code>Box 3D</code>, <code>Crystal</code>), 2D (<code>Corners 2D</code>, <code>Marker 2D</code>, <code>Lock 2D</code>) and <code>Hurt color</code> toggle.'
          },
          {
            type: 'add',
            ru: '<strong>Модуль Crosshair и редактор 17×17</strong>: режимы <code>Custom</code>, <code>Cross</code>, <code>Dot</code>, <code>Circle</code>, рисование ЛКМ/ПКМ, симметрия, превью 1:1 и пресеты.',
            en: '<strong>Crosshair module &amp; 17×17 canvas editor</strong>: <code>Custom</code>, <code>Cross</code>, <code>Dot</code>, <code>Circle</code> modes, LMB/RMB painting, symmetry, 1:1 preview, and presets.'
          },
          {
            type: 'add',
            ru: '<strong>Скейл каждого HUD-виджета</strong>: настройки <code>&lt;Widget&gt; scale</code> (0.50–2.00) в <code>Interface</code> и всплывающее меню по ПКМ в чате.',
            en: '<strong>Per-widget HUD scaling</strong>: individual <code>&lt;Widget&gt; scale</code> sliders (0.50–2.00) in <code>Interface</code> plus right-click scale popup in chat.'
          },
          {
            type: 'add',
            ru: '<strong>Watermark — встроенные показатели</strong>: <code>Name</code>, <code>FPS</code>, <code>BPS</code>, <code>XYZ</code> и <code>Ping</code> переключаются по ПКМ в чате (секция <code>Elements</code>, сохранение в <code>watermark.json</code>).',
            en: '<strong>Watermark — integrated telemetry</strong>: toggle <code>Name</code>, <code>FPS</code>, <code>BPS</code>, <code>XYZ</code>, and <code>Ping</code> via right-click in chat (<code>Elements</code> section, saved to <code>watermark.json</code>).'
          },
          {
            type: 'chg',
            ru: '<strong>Дизайн Watermark</strong>: голова игрока заменена на логотип клиента <code>Catalyst</code>, плашка закруглена.',
            en: '<strong>Watermark redesign</strong>: replaced player head with the <code>Catalyst</code> client icon and rounded the pill shell.'
          },
          {
            type: 'chg',
            ru: '<strong>Move Fix перенесён в Aura</strong>: единый режим <code>Move fix</code> со значениями <code>Free</code>, <code>Focus</code> и <code>Target</code> (включённый targeting).',
            en: '<strong>Move Fix moved into Aura</strong>: unified <code>Move fix</code> setting with <code>Free</code>, <code>Focus</code>, and <code>Target</code> (active targeting).'
          },
          {
            type: 'chg',
            ru: '<strong>Strict UI и увеличенный лоадер</strong>: матовый тёмный стиль для HUD, меню, <code>Alt Manager</code> и <code>Crosshair Editor</code>; окно <code>catalyst-loader.exe</code> увеличено до <code>880×650</code> (<code>1.35×</code>).',
            en: '<strong>Strict UI &amp; larger loader</strong>: matte dark style across HUD, menus, <code>Alt Manager</code>, and <code>Crosshair Editor</code>; <code>catalyst-loader.exe</code> expanded to <code>880×650</code> (<code>1.35×</code>).'
          },
          {
            type: 'rem',
            ru: 'Удалены отдельные виджеты <code>FPS</code>, <code>BPS</code>, <code>XYZ</code> из <code>Interface</code> и самостоятельный модуль <code>Move Fix</code>.',
            en: 'Removed standalone <code>FPS</code>, <code>BPS</code>, <code>XYZ</code> widgets from <code>Interface</code> and the separate <code>Move Fix</code> module.'
          }
        ]
      },
      {
        version: 'v3.0.14',
        build: '#01',
        latest: false,
        dateRu: '07 дек 2026',
        dateEn: '07 Dec 2026',
        commit: 'f04eae2',
        summaryRu: 'Первый публичный релиз Catalyst 3.0.14, лоадер и сайт',
        summaryEn: 'Initial Catalyst 3.0.14 release, native loader, and website',
        items: [
          {
            type: 'add',
            ru: '<strong>База клиента (Fabric 1.21.11)</strong>: <code>Aura</code>, <code>AntiBot</code> (вкл. ReallyWorld), <code>ClickGUI</code> (<code>Panel</code>/<code>CS</code>), <code>Theme Editor</code>, <code>Alt Manager</code>.',
            en: '<strong>Client core (Fabric 1.21.11)</strong>: <code>Aura</code>, <code>AntiBot</code> (incl. ReallyWorld), <code>ClickGUI</code> (<code>Panel</code>/<code>CS</code>), <code>Theme Editor</code>, <code>Alt Manager</code>.'
          },
          {
            type: 'add',
            ru: '<strong>Нативный Rust-лоадер</strong>: автоустановка Fabric + Java 21, каталог модов Modrinth и CurseForge, автообновление с GitHub Releases.',
            en: '<strong>Native Rust loader</strong>: auto-installs Fabric + Java 21, Modrinth &amp; CurseForge browser, and GitHub Releases auto-updater.'
          },
          {
            type: 'add',
            ru: '<strong>Discord Rich Presence</strong>: отображение активного сервера и версии Minecraft в статусе Discord.',
            en: '<strong>Discord Rich Presence</strong>: displays active server and Minecraft version in Discord status.'
          }
        ]
      }
    ];
