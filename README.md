# LightKeeper — подготовка фонарей и аккумуляторов к ночному выходу

Перед выходом я хочу увидеть две вещи: в каком состоянии фонарь и когда его осматривали. В LightKeeper я завожу карточку, записываю результат осмотра и меняю состояние. По номеру карточки получаю сводку. Для готовности нужны обе отметки: состояние `ready` и хотя бы одна запись в журнале. Это учёт решения владельца. Система не измеряет заряд.

Тема «Учёт фонарей и аккумуляторов» зафиксирована в [первой контрольной](https://github.com/Timofey0011-anchous/lightkeeper-devsecops/blob/0f21dde129c9269a8791b3b28c4e2ae70cd14795/README.md). Для финала добавлен сценарий подготовки к выходу. Один и тот же аккумулятор или фонарь можно осматривать несколько раз. Сводка показывает последнюю запись по дате.

## Запуск

Нужны Git и Docker Desktop с Linux-контейнерами либо Docker Engine с Compose v2 и BuildKit. Для первой сборки нужен интернет. Java и PostgreSQL входят в образы. Из PowerShell или обычного терминала:

```sh
git clone --branch final-project https://github.com/Timofey0011-anchous/lightkeeper-devsecops.git
cd lightkeeper-devsecops
docker compose up -d --build --wait
docker compose ps
```

Дождись статуса `healthy` у всех четырёх контейнеров. Порт 8184 открывает каталог: [список оборудования](http://localhost:8184/api/v1/equipment). При первом запуске список пуст. Обычная остановка — `docker compose down`. Для продолжения — `docker compose up -d --wait`.

## Что запущено

| Контейнер | API или данные | Ответственность |
| --- | --- | --- |
| `catalog` · Java 21 · порт 8184 | `/api/v1/equipment` | Добавляет, читает, редактирует и удаляет карточки фонарей и аккумуляторов. Поддерживает фильтры по типу и состоянию. |
| `journal` · Java 21 · порт 8185 | `/api/v1/equipment/{id}/maintenance` | Записывает осмотры и выдаёт историю выбранного предмета в порядке даты и UUID. |
| `briefing` · Java 21 · порт 8186 | `/api/v1/briefings/{id}` | Запрашивает карточку у каталога и историю у журнала. Собирает сводку готовности. |
| `db` · PostgreSQL 16 | Таблицы `equipment` и `maintenance` | Хранит карточки и записи осмотра. Внешний ключ связывает записи по UUID и удаляет историю при удалении карточки. |

У каждого Java-сервиса отдельная папка, свой Dockerfile и маршрут `GET /health`. Внутри контейнеров приложение слушает порт 8080. Java HttpServer принимает запросы, Gson читает и пишет JSON, JDBC используется для запросов к базе. В Dockerfile JDK компилирует код, а `jlink` собирает среду выполнения для финального образа Alpine. Сервисы запускаются от пользователя с UID 10001.

Compose создаёт сеть `workshop` и передаёт адреса соседних сервисов и параметры базы через `environment`. Внутри сети сводка обращается к `http://catalog:8080` и `http://journal:8080`. У базы адрес `db:5432`. Каталог и журнал используют общий PostgreSQL. Внешние порты привязаны к localhost. Если порт занят, задай `CATALOG_PORT`, `JOURNAL_PORT` или `BRIEFING_PORT` в файле `.env` рядом с Compose и замени номер в примерах.

Таблицы создаёт [db/init.sql](db/init.sql) при первом старте пустой базы. Именованный том `db_data` смонтирован в `/var/lib/postgresql/data`. С именем проекта по умолчанию Docker покажет его как `lightkeeper_db_data`. Команда `docker compose down -v` удаляет том вместе с записями. Для проверки сохранности используй обычный `down`.

## Сценарий в Windows PowerShell

Выполняй блоки по порядку в одном окне, из папки проекта. Имя переменной `$cardId` содержит UUID именно твоего фонаря. [Протокол проверки](docs/evidence/final-run.txt) содержит команды и ответы из чистой копии с GitHub. Для скриншотов в отчёте фонарь создавался отдельно. [Вывод команд со скриншотов](docs/evidence/screens/session.txt).

**1. Добавить фонарь и проверить его до осмотра.**

```powershell
$catalog = "http://localhost:8184/api/v1/equipment"
$journal = "http://localhost:8185/api/v1/equipment"
$briefing = "http://localhost:8186/api/v1/briefings"
$card = curl.exe -fsS -H "Content-Type: application/json" --data-binary "@examples/flashlight.json" $catalog | ConvertFrom-Json
$cardId = $card.id
$card
curl.exe -fsS "$briefing/$cardId"
```

Ожидаются `status: needs_service`, `readyForTrip: false`, `lastInspection: null`.

**2. Записать осмотр и отметить состояние.**

```powershell
curl.exe -i -H "Content-Type: application/json" --data-binary "@examples/inspection.json" "$journal/$cardId/maintenance"
curl.exe -i -X PATCH -H "Content-Type: application/json" --data-binary "@examples/ready.json" "$catalog/$cardId"
```

Журнал отвечает `201 Created` и возвращает номер осмотра. Каталог отвечает `200 OK` и возвращает карточку с состоянием `ready`.

**3. Открыть сводку и посмотреть внутренние запросы.**

```powershell
curl.exe -fsS "$briefing/$cardId" | ConvertFrom-Json | ConvertTo-Json -Depth 4
docker compose logs --tail=6 briefing
```

В сводке появятся `readyForTrip: true`, дата и заметка. В журнале контейнера видны два исходящих HTTP-запроса с кодом 200 — в каталог и журнал осмотров.

**4. Пересоздать контейнеры и проверить тот же UUID.**

```powershell
docker compose down
docker compose up -d --wait
curl.exe -fsS "$briefing/$cardId"
docker compose exec -T db psql -U keeper -d lightkeeper -c "SELECT id, model, status FROM equipment WHERE id='$cardId';"
docker volume ls --filter name=lightkeeper_db_data
```

Должны совпасть UUID фонаря, UUID осмотра и состояние. SQL показывает ту же карточку в PostgreSQL. Для второго типа оборудования можно создать аккумулятор из [data/create-equipment.json](data/create-equipment.json) тем же POST-запросом.

## Схема и отчёт

[Схема C4 в PDF](docs/architecture.pdf) · [редактируемая схема для diagrams.net](docs/architecture.drawio) · [отчёт со скриншотами](docs/report.pdf) · [редактируемый отчёт Word](docs/report.docx) · [порядок показа на защите](docs/demo.md)

В C1 показаны владелец и LightKeeper. В C2 — три Java-сервиса, база и связи. В C3 увеличен сервис сводки: HTTP-обработчик, клиент соседних сервисов и правило готовности. Все три уровня есть в обоих файлах архитектуры.
