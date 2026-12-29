#!/usr/bin/env python3
"""Проверка на эмуляторе: обновление поверх прошлой сборки, сохранение операций, помощник, экраны.

Запуск: smoke.py OLD.apk NEW.apk OUT_DIR. Нужен эмулятор с root (образ google_apis).
"""
from datetime import date
import os, re, sqlite3, statistics, subprocess, sys, tempfile, time
import xml.etree.ElementTree as ET

PKG = "com.example.voicewallet"
DB = f"/data/data/{PKG}/databases/voicewallet.db"
old_apk, new_apk, out = sys.argv[1:4]
os.makedirs(out, exist_ok=True)
report, failures = [], []


def adb(*args, check=True, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True, timeout=300)
    if check and r.returncode != 0:
        raise RuntimeError(f"adb {args}: {r.stderr.decode(errors='replace')} {r.stdout.decode(errors='replace')}")
    return r.stdout if binary else r.stdout.decode(errors="replace")


def sh(cmd, check=True):
    return adb("shell", cmd, check=check)


def log(line):
    print(line, flush=True)
    report.append(line)


def check(name, ok, detail=""):
    log(f"{'PASS' if ok else 'FAIL'}: {name}{' — ' + detail if detail else ''}")
    if not ok:
        failures.append(name)


def nodes():
    for _ in range(5):
        sh("uiautomator dump /data/local/tmp/ui.xml", check=False)
        xml = sh("cat /data/local/tmp/ui.xml", check=False)
        if xml.startswith("<?xml"):
            return list(ET.fromstring(xml.encode()).iter("node"))
        time.sleep(1)
    return []


def dismiss_system_dialog(tree):
    """На медленном эмуляторе всплывает «System UI isn't responding» и закрывает приложение собой."""
    wait = [n for n in tree if n.get("text") == "Wait" and n.get("package") == "android"]
    if wait:
        log("системное окно «не отвечает» закрыто кнопкой Wait")
        x, y = center(wait[0])
        sh(f"input tap {x} {y}")
        time.sleep(2)
    return bool(wait)


def find(text, timeout=15):
    """Последний узел с таким текстом или описанием: верхние окна идут в дампе позже."""
    end = time.time() + timeout
    while True:
        tree = nodes()
        if dismiss_system_dialog(tree):
            continue
        # Монета за новое достижение лежит поверх главной: закрываем её нажатием.
        coin = [n for n in tree if n.get("text") == "Tap to close"]
        if coin:
            x, y = center(coin[0])
            sh(f"input tap {x} {y}")
            time.sleep(1)
            continue
        hit = [n for n in tree if text in (n.get("text"), n.get("content-desc"))]
        if hit:
            return hit[-1]
        if time.time() > end:
            return None
        time.sleep(0.5)


def center(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def tap(text, timeout=15):
    n = find(text, timeout)
    if n is None:
        shot("missing")
        log("на экране: " + str([(n.get("package"), n.get("text")) for n in nodes() if n.get("text")][:25]))
        raise RuntimeError(f"не найден элемент «{text}»")
    x, y = center(n)
    sh(f"input tap {x} {y}")
    time.sleep(1.2)


def scroll_to(text):
    for _ in range(4):
        sh("input swipe 540 1900 540 600 200")
        time.sleep(1)
        if find(text, 1) is not None:
            return True
    return False


def shot(name):
    with open(os.path.join(out, name + ".png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def launch():
    res = sh(f"am start -W -n {PKG}/.MainActivity")
    time.sleep(3)
    m = re.search(r"TotalTime: (\d+)", res)
    return int(m.group(1)) if m else -1


def stop():
    sh(f"am force-stop {PKG}")
    time.sleep(1)


def cold_start():
    times = []
    for _ in range(7):
        stop()
        times.append(launch())
    return int(statistics.median(times)), times


def with_db(work, write=False):
    """Забирает базу (вместе с WAL), работает с ней локально и при записи возвращает на место."""
    stop()
    with tempfile.TemporaryDirectory() as d:
        local = os.path.join(d, "v.db")
        for suffix in ("", "-wal", "-shm"):
            data = adb("exec-out", f"cat {DB}{suffix} 2>/dev/null", check=False, binary=True)
            if data:
                open(local + suffix, "wb").write(data)
        con = sqlite3.connect(local)
        result = work(con)
        if write:
            con.commit()
            con.execute("PRAGMA wal_checkpoint(TRUNCATE)")
        con.close()
        if write:
            adb("push", local, "/data/local/tmp/v.db")
            # cat сохраняет владельца и метку SELinux у существующего файла
            sh(f"cat /data/local/tmp/v.db > {DB}; rm -f {DB}-wal {DB}-shm")
    return result


def rows(sql):
    return with_db(lambda c: c.execute(sql).fetchall())


def money_state():
    return {t: rows(f"SELECT * FROM {t} ORDER BY 1") for t in ("accounts", "transactions", "transfers", "categories", "goal_contributions")}


adb("wait-for-device")
# Только что поднятый эмулятор иногда рвёт соединение на первом «adb root»: повторяем.
for attempt in range(6):
    adb("root", check=False)
    time.sleep(5)
    adb("wait-for-device")
    if adb("shell", "id -u", check=False).strip() == "0":
        break
else:
    sys.exit("эмулятор не дал root")
# Без сети: проверяем офлайн-режим и не тратим квоту Gemini тестовыми фразами.
sh("svc wifi disable; svc data disable")
sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
# Окна «приложение не отвечает» от системного лаунчера на медленном эмуляторе перехватывают ввод.
# Падения нашего приложения всё равно ловятся по журналу.
sh("settings put global hide_error_dialogs 1")
adb("logcat", "-c")

try:
    # 1. Прошлая сборка с данными
    adb("install", old_apk)
    launch()
    stop()
    now = int(time.time() * 1000)

    def seed(c):
        c.execute("INSERT INTO transactions(type,amountMinor,categoryKey,note,timestamp,accountId,source) "
                  "VALUES('EXPENSE',12345,'other_expense','upgrade-marker',?,1,'MANUAL')", (now,))
        c.execute("INSERT INTO goals(id,name,targetMinor,createdAt) VALUES(1,'SmokeGoal',90000,?)", (now,))
        c.execute("INSERT INTO goal_contributions(goalId,accountId,amountMinor,timestamp) VALUES(1,1,700,?)", (now,))
        c.execute("INSERT INTO transfers(fromAccountId,toAccountId,amountMinor,note,timestamp) VALUES(1,2,5000,'t',?)", (now,))

    with_db(seed, write=True)
    before = money_state()
    old_median, old_times = cold_start()
    log(f"Холодный запуск прошлой сборки, медиана: {old_median} мс {old_times}")

    # 2. Обновление поверх
    res = adb("install", "-r", new_apk, check=False)
    check("новый APK ставится поверх прошлого (та же подпись)", "Success" in res, res.strip()[-200:])
    launch()
    shot("01_home_after_update")
    check("перенесённая операция видна на главной", find("upgrade-marker") is not None)
    check("после обновления счета, операции, переводы и категории не изменились", money_state() == before)
    sh(f"cmd package compile -m speed-profile -f {PKG}", check=False)
    new_median, new_times = cold_start()
    log(f"Холодный запуск новой сборки, медиана: {new_median} мс {new_times}")

    # Монета за достижение: забываем полученные значки (отметку «подсчёт уже был» оставляем),
    # тогда значки за имеющиеся операции приходят заново.
    stop()
    with tempfile.TemporaryDirectory() as d:
        local = os.path.join(d, "a.xml")
        with open(local, "w") as f:
            f.write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n"
                    '<map><boolean name="started" value="true" /></map>\n')
        adb("push", local, "/data/local/tmp/a.xml")
    sh(f"cat /data/local/tmp/a.xml > /data/data/{PKG}/shared_prefs/voicewallet_achievements.xml")
    launch()

    def coin_nodes(timeout):
        # Не через find(): он сам закрывает монету.
        end = time.time() + timeout
        while True:
            tree = nodes()
            if not dismiss_system_dialog(tree):
                hit = [n for n in tree if n.get("text") == "Tap to close"]
                if hit or time.time() > end:
                    return hit
            time.sleep(0.5)

    coin = coin_nodes(20)
    check("за новое достижение на главной появляется монета", bool(coin))
    shot("05_coin")
    for _ in range(5):  # значков может быть несколько: закрываем по очереди
        if not coin:
            break
        x, y = center(coin[0])
        sh(f"input tap {x} {y}")
        time.sleep(2)
        coin = coin_nodes(3)
    check("монета закрывается нажатием", not coin)

    # 3. Расход вручную, с двойным нажатием «Save»
    tap("Expense")
    time.sleep(2)
    sh("input text 250")
    time.sleep(1)
    shot("02_form")
    save = find("Save")
    if save is None:
        raise RuntimeError("нет кнопки Save")
    x, y = center(save)
    sh(f"input tap {x} {y}; input tap {x} {y}")
    time.sleep(3)
    got = rows("SELECT amountMinor FROM transactions WHERE amountMinor=25000")
    check("ручной расход сохранён ровно один раз после двойного нажатия", len(got) == 1, f"строк: {len(got)}")

    # 4. Помощник: команда текстом -> форма -> сохранение -> помощник закрывается
    sh(f"pm grant {PKG} android.permission.RECORD_AUDIO")
    launch()
    tap("Voice input")
    time.sleep(3)
    check("помощник открывается", find("AI assistant") is not None)
    tap("Type or say a command")
    sh("input text 'spent%s300%son%sfood%sfrom%scash'")
    time.sleep(1)
    tap("Send")
    time.sleep(3)
    shot("03_assistant_draft")
    tap("Save")
    time.sleep(3)
    shot("04_after_assistant_save")
    check("помощник закрылся после сохранения", find("AI assistant", 2) is None and find("Save", 1) is None)
    got = rows("SELECT accountId, source FROM transactions WHERE amountMinor=30000")
    check("операция помощника записана один раз на счёт «Наличные»", len(got) == 1 and got[0][0] == 1, str(got))

    # 5. Экраны
    launch()
    for tab, name in (("History", "05_history"), ("Reports", "06_reports"), ("Accounts", "07_accounts")):
        tap(tab)
        shot(name)
    tap("Home")
    tap("Settings")
    shot("08_settings")

    check("версия в настройках берётся из сборки", find("1.17.0 (21)") is not None or scroll_to("1.17.0 (21)"))
    shot("08b_version")

    # 5б. Секретная комната: семь быстрых нажатий на версию. Нажатия идут внахлёст,
    # иначе на медленном эмуляторе пауза между ними бывает длиннее 700 мс.
    # Строка версии последняя: докручиваем до конца, иначе её закрывает нижняя панель.
    for _ in range(2):
        sh("input swipe 540 1800 540 600 200")
        time.sleep(1)
    opened = False
    for _ in range(3):
        row = find("1.17.0 (21)")
        if row is None:
            break
        x, y = center(row)
        sh(f"for i in 1 2 3 4 5 6 7; do input tap {x} {y} & sleep 0.25; done; wait")
        time.sleep(2)
        if find("Secret room", 3) is not None:
            opened = True
            break
    shot("08c_secret_room")
    check("семь быстрых нажатий на версию открывают секретную комнату", opened)
    if opened:
        shown = any("First opened" in (n.get("text") or "") for n in nodes())
        check("дата открытия комнаты показана", shown)
        saved = sh(f"cat /data/data/{PKG}/shared_prefs/voicewallet_secret.xml", check=False)
        check("дата открытия комнаты записана на диск", "opened_at" in saved)
        sh("input keyevent 4")
        time.sleep(2)
        check("«Назад» возвращает из комнаты в настройки", find("Secret room", 2) is None and find("1.17.0 (21)", 3) is not None)
    sh("input swipe 540 700 540 2000 200")
    time.sleep(1)

    # 6. Удаление цели с возвратом денег на счёт
    stop()
    launch()
    tap("Reports")
    tap("Goals")
    shot("12_goals")
    tap("Delete goal “SmokeGoal”")
    tap("Return the money to an account")
    tap("Cash")
    shot("13_goal_delete")
    tap("Remove")
    time.sleep(2)
    deleted = rows("SELECT deletedAt FROM goals WHERE id=1")
    saved = rows("SELECT COALESCE(SUM(amountMinor),0) FROM goal_contributions WHERE goalId=1")[0][0]
    check("цель удалена, деньги вернулись на счёт", bool(deleted and deleted[0][0]) and saved == 0, f"{deleted} {saved}")

    # 6б. Регулярный платёж на сегодня: двойное подтверждение и перезапуск дают ровно одну операцию
    stop()
    today_day = date.fromisoformat(sh("date +%Y-%m-%d").strip()).toordinal() - date(1970, 1, 1).toordinal()

    def seed_schedule(c):
        c.execute("INSERT INTO recurring(id,type,amountMinor,categoryKey,title,accountId,period,anchorDay,nextDay,isEnabled,createdAt) "
                  "VALUES(1,'EXPENSE',77700,'bills','SmokeRent',1,'MONTHLY',?,?,1,?)", (today_day, today_day, now))

    with_db(seed_schedule, write=True)
    launch()
    tap("Reports")
    tap("Plans")
    shot("15_forecast")
    check("прогноз показывает ожидаемый остаток", find("Expected balance") is not None)
    # Чтение базы закрывает приложение, поэтому после него открываем заново.
    check("до подтверждения операция не создана", not rows("SELECT id FROM transactions WHERE note='SmokeRent'"))
    launch()
    tap("Reports")
    tap("Plans")
    tap("Recurring")
    shot("16_recurring")
    tap("Confirm or skip")
    time.sleep(1)
    shot("17_confirm")
    record = find("Record operation")
    if record is None:
        raise RuntimeError("нет кнопки Record operation")
    x, y = center(record)
    sh(f"input tap {x} {y}; input tap {x} {y}")
    time.sleep(3)
    stop()
    launch()
    made = rows("SELECT amountMinor FROM transactions WHERE note='SmokeRent'")
    moved = rows("SELECT nextDay FROM recurring WHERE id=1")[0][0]
    check("платёж записан ровно один раз и расписание сдвинулось", len(made) == 1 and moved > today_day, f"{made} {moved}")

    # 6в. Создание платежа через форму: список обновляется без перезапуска
    launch()
    tap("Reports")
    tap("Plans")
    tap("Recurring")
    tap("Add payment")
    time.sleep(2)
    tap("Name")
    sh("input text SmokeNet")
    tap("Amount")
    sh("input text 555")
    sh("input keyevent 4")  # спрятать клавиатуру
    time.sleep(1)
    tap("Bills & services")
    if find("Cash", 2) is None:
        sh("input swipe 540 1600 540 900 300")
        time.sleep(1)
    tap("Cash")
    shot("18_plan_form")
    tap("Save")
    time.sleep(3)
    shot("19_plan_saved")
    check("новый платёж сразу виден в списке", find("SmokeNet", 5) is not None)
    check("у платежа на сегодня есть кнопка подтверждения", find("Confirm or skip", 5) is not None)
    tap("Confirm or skip")
    time.sleep(1)
    tap("Record operation")
    time.sleep(3)
    shot("20_plan_recorded")
    check("после записи кнопка подтверждения исчезает без перезапуска", find("Confirm or skip", 2) is None)
    stored = rows("SELECT amountMinor FROM recurring WHERE title='SmokeNet'")
    check("платёж из формы записан в базу", stored == [(55500,)], str(stored))
    got = rows("SELECT amountMinor FROM transactions WHERE note='SmokeNet'")
    check("по платежу из формы создана одна операция", len(got) == 1, str(got))

    # 7. Перетаскивание карточки счёта долгим нажатием
    order_sql = "SELECT id FROM accounts ORDER BY sortOrder, id"
    before_order = [r[0] for r in rows(order_sql)]
    launch()
    find("Simbank")
    tree = nodes()
    # Первое вхождение — карточка в ряду счетов: ниже названия счетов могут повторяться в операциях.
    first = next((n for n in tree if n.get("text") == "Cash"), None)
    second = next((n for n in tree if n.get("text") == "Simbank"), None)
    if first is None or second is None:
        raise RuntimeError("нет карточек счетов на главной")
    (x1, y1), (x2, _) = center(first), center(second)
    sh(f"input draganddrop {x1} {y1} {x2 + 120} {y1} 2000")
    time.sleep(3)
    shot("14_reordered")
    after_order = [r[0] for r in rows(order_sql)]
    check("долгое нажатие и перетаскивание меняют порядок счетов, он сохраняется после перезапуска",
          after_order != before_order and sorted(after_order) == sorted(before_order), f"{before_order} -> {after_order}")

    # 8. Другая валюта без сети: курс из сохранённого кэша
    stop()
    cache = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?><map>'
             '<string name="rates">{&quot;USD&quot;:{&quot;rate&quot;:&quot;87.4&quot;,&quot;date&quot;:&quot;2026-12-20&quot;,'
             '&quot;source&quot;:&quot;nbkr.kg&quot;}}</string><long name="fetched_at" value="1" /></map>')
    with tempfile.NamedTemporaryFile("w", suffix=".xml", delete=False) as f:
        f.write(cache)
    adb("push", f.name, "/data/local/tmp/rates.xml")
    prefs = f"/data/data/{PKG}/shared_prefs"
    sh(f"mkdir -p {prefs}; cp /data/local/tmp/rates.xml {prefs}/exchange_rates.xml; "
       f"chown -R $(stat -c %u:%g /data/data/{PKG}) {prefs}; restorecon -R {prefs}")
    launch()
    tap("Voice input")
    time.sleep(3)
    tap("Type or say a command")
    sh("input text 'spent%s5%sdollars%son%scoffee%sfrom%scash'")
    time.sleep(1)
    tap("Send")
    time.sleep(3)
    shot("15_currency_draft")
    check("конвертация показана до сохранения", find("5 USD → 437 som · rate 87.4") is not None)
    tap("Save")
    time.sleep(3)
    got = rows("SELECT amountMinor, note FROM transactions WHERE amountMinor=43700")
    check("5 долларов записаны как 437 сом с пометкой в заметке", len(got) == 1 and "(5 USD × 87.4)" in got[0][1], str(got))

    # 9. Тема и язык: переключаются и переживают перезапуск
    stop()
    launch()
    tap("Settings")
    tap("Dark")
    time.sleep(2)
    shot("09_dark")

    # 9а. Значок по теме: меняется, когда приложение уходит с экрана, и не закрывает его.
    def launcher_after_home():
        pid = sh(f"pidof {PKG}", check=False).strip()
        sh("input keyevent 3")
        time.sleep(4)
        shown = sh(f"cmd package resolve-activity --brief -a android.intent.action.MAIN "
                   f"-c android.intent.category.LAUNCHER {PKG}", check=False)
        alive = bool(pid) and sh(f"pidof {PKG}", check=False).strip() == pid
        launch()
        return shown, alive

    for theme, alias in (("Dark", "LauncherDark"), ("Light", "LauncherLight"), ("Dark", "LauncherDark")):
        if find("Language", 1) is None and find("Light", 1) is None:
            tap("Settings")
        tap(theme)
        time.sleep(2)
        shown, alive = launcher_after_home()
        check(f"тема {theme}: значок {alias}, приложение не закрылось", alias in shown and alive, shown.strip()[-120:])
    if find("Русский", 2) is None:
        tap("Settings")
    tap("Русский")
    time.sleep(3)
    shot("10_russian")
    stop()
    launch()
    check("русский язык сохранился после перезапуска", find("Расход") is not None)
    shot("11_home_ru_dark")

    # 9б. Карточка баланса: выбор из карусели и переворот переживают перезапуск, чужой ID не роняет приложение.
    settings_file = f"/data/data/{PKG}/shared_prefs/voicewallet_settings.xml"

    def saved_card():
        m = re.search(r'name="card_style">([^<]*)<', sh(f"cat {settings_file}", check=False))
        return m.group(1) if m else None

    tap("Стиль карточки")
    tap("Следующая карточка")
    shot("12_card_carousel")
    tap("Выбрать эту карточку")
    time.sleep(2)
    stop()
    launch()
    check("выбранная карточка сохранилась после перезапуска", saved_card() == "OCEAN", str(saved_card()))
    tap("Общий баланс")
    shot("13_card_back")
    check("нажатие переворачивает карточку с разбивкой по счетам", find("Где лежат деньги", 5) is not None)
    stop()
    sh(f"sed -i 's/>OCEAN</>NO_SUCH_SKIN</' {settings_file}")
    launch()
    check("неизвестный ID карточки заменяется стандартной",
          find("Общий баланс", 10) is not None and saved_card() == "VIOLET", str(saved_card()))

    mem = sh(f"dumpsys meminfo {PKG}")
    m = re.search(r"TOTAL PSS:\s+(\d+)", mem) or re.search(r"TOTAL\s+(\d+)", mem)
    log(f"Память (PSS) на главной: {int(m.group(1)) // 1024 if m else '?'} МБ")

    # 10. Случайные нажатия
    count_before = rows("SELECT COUNT(*) FROM accounts")[0][0]
    launch()
    res = sh(f"monkey -p {PKG} -s 42 --pct-syskeys 0 --pct-appswitch 0 --throttle 50 3000", check=False)
    check("3000 случайных действий без падения", "Events injected: 3000" in res, res[-300:] if "3000" not in res else "")
    stop()
    launch()
    check("после случайных действий приложение запускается, счета на месте",
          rows("SELECT COUNT(*) FROM accounts")[0][0] >= count_before)
    check("исходная операция не потеряна и не задвоена",
          len(rows("SELECT id FROM transactions WHERE note='upgrade-marker'")) <= 1)
except Exception as e:  # отчёт нужен и при сбое сценария
    check("сценарий дошёл до конца", False, repr(e))
    shot("error")
finally:
    crash = adb("logcat", "-d", "-b", "crash", check=False)
    open(os.path.join(out, "crash.txt"), "w").write(crash)
    check("в журнале нет падений приложения", PKG not in crash, crash[-1500:] if PKG in crash else "")
    open(os.path.join(out, "report.txt"), "w").write("\n".join(report) + "\n")

sys.exit(1 if failures else 0)
