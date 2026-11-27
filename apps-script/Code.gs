/**
 * Gym Log ↔ Google Sheets.  ВЕРСІЯ СКРИПТА: 8
 *
 * Після вставки перевірте: ⚙ в апці → «Зберегти й перевірити» покаже «скрипт v8»,
 * а адреса веб-застосунку в браузері — {"ok":true,"app":"gym-log","version":8}.
 *
 * Ключ НЕ в цьому файлі, тож його можна замінювати цілком, нічого не вписуючи.
 * Ключ створюється сам (меню таблиці «Gym Log → Підключити телефон») і живе у властивостях скрипта.
 * Старий спосіб теж працює: окремий файл Token.gs з рядком  const TOKEN = 'ваш-ключ';
 *
 * Оновлення: ⚙ в апці → «Скопіювати новий скрипт» → у Code.gs виділити все й вставити → Зберегти →
 * Deploy → Manage deployments → ✏️ → Version: New version → Deploy.
 *
 * Перше встановлення: Розширення → Apps Script, вставити цей файл, зберегти;
 * Deploy → New deployment → Web app, Execute as: Me, Who has access: Anyone → Deploy;
 * оновити таблицю → меню «Gym Log → Підключити телефон» → відсканувати QR телефоном.
 *
 * @OnlyCurrentDoc  скрипт отримує доступ лише до цієї таблиці, а не до всіх ваших файлів
 */
const SCRIPT_VERSION = 8;     // збільшується з кожною зміною цього файлу
const APP_URL = 'https://svarogrud.github.io/gym-log/';
// Ключ: TOKEN з Token.gs (якщо є), інакше — згенерований і збережений у властивостях скрипта
function token_() {
  const t = typeof TOKEN === 'undefined' ? '' : String(TOKEN).trim();
  if (t && t.indexOf('ЗАМІНІТЬ') !== 0) return t;
  return PropertiesService.getScriptProperties().getProperty('TOKEN') || '';
}
function ensureToken_() {
  let t = token_();
  if (!t) {
    t = (Utilities.getUuid() + Utilities.getUuid()).replace(/-/g, '').slice(0, 40);
    PropertiesService.getScriptProperties().setProperty('TOKEN', t);
  }
  return t;
}
// Журнал: «Sheet1», а в новій таблиці — перший аркуш, що не є службовим («Аркуш1» тощо)
function journal_(ss) {
  const sh = ss.getSheetByName(SHEET_NAME);
  if (sh) return sh;
  const skip = [PROGRAM_NAME, DAYS_NAME, 'Профіль', 'Вага'];
  return ss.getSheets().filter(s => skip.indexOf(s.getName()) < 0)[0] || null;
}
// Короткий відбиток таблиці (не сам ID): апка за ним розрізняє «свою» таблицю
function sheetHash_(ss) {
  return Utilities.computeDigest(Utilities.DigestAlgorithm.SHA_256, ss.getId(), Utilities.Charset.UTF_8)
    .slice(0, 8).map(b => ('0' + ((b + 256) % 256).toString(16)).slice(-2)).join('');
}

/** Меню в таблиці. */
function onOpen() {
  SpreadsheetApp.getUi().createMenu('Gym Log')
    .addItem('Підключити телефон', 'showConnect')
    .addItem('Новий ключ (від’єднати всі телефони)', 'resetToken')
    .addToUi();
}
function resetToken() {
  const ui = SpreadsheetApp.getUi();
  if (typeof TOKEN !== 'undefined' && String(TOKEN).trim()) { ui.alert('Ключ задано у файлі Token.gs — змініть його там.'); return; }
  if (ui.alert('Створити новий ключ? Телефони доведеться підключити знову.', ui.ButtonSet.OK_CANCEL) !== ui.Button.OK) return;
  PropertiesService.getScriptProperties().deleteProperty('TOKEN');
  showConnect();
}
/** Вікно з QR і кодом підключення для апки. */
function showConnect() {
  const tok = ensureToken_();
  let url = '';
  try { url = ScriptApp.getService().getUrl() || ''; } catch (e) {}
  if (!/\/exec$/.test(url)) url = PropertiesService.getScriptProperties().getProperty('URL') || '';
  const t = HtmlService.createTemplate(CONNECT_HTML);
  t.tok = tok; t.url = url; t.app = APP_URL;
  SpreadsheetApp.getUi().showModalDialog(t.evaluate().setWidth(420).setHeight(560), 'Gym Log — підключити телефон');
}
function rememberUrl(u) { if (/^https:\/\/script\.google\.com\/.*\/exec$/.test(u)) PropertiesService.getScriptProperties().setProperty('URL', u); }

const CONNECT_HTML = `<!doctype html><html><head><meta charset="utf-8">
<script src="https://cdnjs.cloudflare.com/ajax/libs/qrcodejs/1.0.0/qrcode.min.js"></script>
<style>body{font:14px/1.45 system-ui,sans-serif;margin:0;color:#14181b}ol{padding-left:18px;margin:0 0 10px}
input,textarea{width:100%;box-sizing:border-box;font:13px monospace;padding:6px;border:1px solid #bbb;border-radius:6px}
button{margin-top:8px;padding:8px 12px;border:0;border-radius:6px;background:#ff6a3d;color:#14181b;font-weight:700;cursor:pointer}
#qr{margin:12px auto;width:200px}#out[hidden]{display:none}small{color:#555}</style></head><body>
<ol><li>Якщо ще не зробили: <b>Deploy → New deployment</b> → тип <b>Web app</b>, <i>Execute as: Me</i>, <i>Who has access: Anyone</i> → Deploy. Скопіюйте <b>Web app URL</b>.</li>
<li>Вставте адресу сюди й натисніть «Показати QR».</li>
<li>Відскануйте QR камерою телефона — апка відкриється вже підключеною. На iPhone: потім «Поділитися → На екран “Додому”», а якщо там знову попросить налаштування — ⚙ → вставте код нижче.</li></ol>
<input id="u" placeholder="https://script.google.com/macros/s/…/exec" value="<?= url ?>">
<button onclick="go()">Показати QR</button>
<div id="out" hidden><div id="qr"></div>
<small>Код підключення (для ⚙ в апці):</small><textarea id="code" rows="3" readonly onclick="this.select()"></textarea>
<small>Посилання:</small> <a id="lnk" target="_blank">відкрити апку</a></div>
<script>
var TOK=<?!= JSON.stringify(tok) ?>, APP=<?!= JSON.stringify(app) ?>;
function b64(s){return btoa(unescape(encodeURIComponent(s))).split('+').join('-').split('/').join('_').replace(/=+$/,'')}
function go(){var u=document.getElementById('u').value.trim();
 if(u.indexOf('https://script.google.com/')!==0||u.slice(-5)!=='/exec'){alert('Адреса має закінчуватися на /exec');return}
 google.script.run.rememberUrl(u);
 var code=b64(JSON.stringify({u:u,t:TOK})),link=APP+'#setup='+code;
 document.getElementById('out').hidden=false;document.getElementById('code').value=code;document.getElementById('lnk').href=link;
 var q=document.getElementById('qr');q.innerHTML='';new QRCode(q,{text:link,width:200,height:200,correctLevel:QRCode.CorrectLevel.L});}
if(document.getElementById('u').value)go();
</script></body></html>`;
const SHEET_NAME = 'Sheet1';     // журнал: вправи в рядках, тренування в стовпцях
const PROGRAM_NAME = 'Програма'; // вправи: назва в журналі, назва в апці, тип, дні, підходи, повтори, вага, примітка, ID, медіа
const DAYS_NAME = 'Дні';         // дні (порядок рядків = порядок в апці): №, назва, опис, колір, іконка, порядок вправ

/** Відкрийте адресу веб-застосунку в браузері: має з’явитися {"ok":true,...}. */
function doGet() {
  return json({ ok: true, app: 'gym-log', version: SCRIPT_VERSION });
}

function doPost(e) {
  let req;
  try {
    req = JSON.parse(e.postData.contents);
  } catch (err) {
    return json({ ok: false, error: 'bad_json' });
  }
  const tok = token_();
  if (!tok) return json({ ok: false, error: 'no_token' });
  if (req.token !== tok) return json({ ok: false, error: 'bad_token' });

  const lock = LockService.getScriptLock();
  lock.waitLock(20000);
  try {
    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const sh = journal_(ss);
    if (!sh) return json({ ok: false, error: 'no_sheet', message: 'Немає аркуша журналу' });

    switch (req.action) {
      case 'ping':
        return json({ ok: true, title: ss.getName(), version: SCRIPT_VERSION, sheet: sheetHash_(ss) });
      case 'read': {
        // Значення так, як їх видно в таблиці, і колір заливки кожної клітинки
        // lastCols: лише колонка A і останні N стовпців (для автооновлення); offset — скільки стовпців пропущено
        const r = sh.getDataRange();
        const n = parseInt(req.lastCols, 10) || 0;
        const rows = r.getNumRows(), cols = r.getNumColumns();
        if (n > 0 && cols - 1 > n) {
          const start = cols - n + 1;
          const a = sh.getRange(1, 1, rows, 1), t = sh.getRange(1, start, rows, n);
          const av = a.getDisplayValues(), ab = a.getBackgrounds(), tv = t.getDisplayValues(), tb = t.getBackgrounds();
          return json({ ok: true, offset: start - 2,
            values: av.map((x, i) => x.concat(tv[i])), colors: ab.map((x, i) => x.concat(tb[i])) });
        }
        return json({ ok: true, values: r.getDisplayValues(), colors: r.getBackgrounds() });
      }
      case 'write':
        return json(write(sh, req));
      case 'program':
        return json(readProgram(ss));
      case 'initProgram':
        return json(initProgram(ss, req));
      case 'addExercise':
        return json(addExercise(ss, req));
      case 'saveDayOrder':
        return json(saveDayOrder(ss, req));
      case 'setExerciseDays':
        return json(setExerciseDays(ss, req));
      case 'setExerciseField':
        return json(setExerciseField(ss, req));
      case 'saveProfile':
        return json(saveProfile(ss, req));
      case 'readProfile':
        return json(readProfile(ss));
      default:
        return json({ ok: false, error: 'bad_action' });
    }
  } catch (err) {
    return json({ ok: false, error: 'script', message: String((err && err.message) || err) });
  } finally {
    lock.releaseLock();
  }
}

/**
 * Записує одне тренування в один стовпець.
 * req: { date: '01.11.2026', iso: '2026-11-01', col: number|null, fixedCol: bool,
 *        taken: number[], color: '#ff9900', items: [{ row, name, text, done }] }
 * Стовпець: той, у який це тренування вже писало; або останній, якщо в ньому та сама дата;
 * інакше новий стовпець праворуч.
 */
function write(sh, req) {
  const lastCol = Math.max(sh.getLastColumn(), 1);
  const header = sh.getRange(1, 1, 1, lastCol).getDisplayValues()[0];
  const taken = req.taken || [];
  let col = null;
  let reused = false;
  let conflict = false;
  // Хто записав стовпець: примітка в заголовку «gym-log <пристрій> <тренування>».
  // Стовпець іншого пристрою не перезаписуємо (крім явного редагування імпортованого тренування — fixedCol).
  const owner = c => { const m = /^gym-log (\S+) /.exec(sh.getRange(1, c).getNote() || ''); return m ? m[1] : ''; };
  const foreign = c => !!req.dev && c <= lastCol && !!owner(c) && owner(c) !== req.dev;

  if (req.col) {
    const h = header[req.col - 1];
    const empty = h === undefined || h === '';
    if (req.fixedCol || empty || sameDate(h, req.iso)) {
      if (!req.fixedCol && !empty && foreign(req.col)) conflict = true;
      else { col = req.col; reused = !empty; }
    }
  }
  if (!col && lastCol > 1 && sameDate(header[lastCol - 1], req.iso) && taken.indexOf(lastCol) < 0) {
    if (foreign(lastCol)) conflict = true;
    else { col = lastCol; reused = true; }
  }
  if (!col) col = lastCol + 1;
  if (!reused) sh.getRange(1, col).setNumberFormat('@').setValue(req.date);
  if (req.dev && req.key) sh.getRange(1, col).setNote('gym-log ' + req.dev + ' ' + req.key);

  // Назви вправ у колонці A: для нових вправ шукаємо рядок за назвою або додаємо внизу
  const lastRow = Math.max(sh.getLastRow(), 1);
  const names = sh.getRange(1, 1, lastRow, 1).getDisplayValues().map(r => norm(r[0]));
  let lastNamed = 0;
  names.forEach((n, i) => { if (n) lastNamed = i + 1; });

  const rows = [];
  (req.items || []).forEach(it => {
    let row = it.row;
    if (!row) {
      const i = names.indexOf(norm(it.name));
      if (i >= 0) {
        row = i + 1;
      } else {
        row = ++lastNamed;
        sh.getRange(row, 1).setValue(it.name);
        names[row - 1] = norm(it.name);
      }
      rows.push({ name: it.name, row: row });
    }
    const cell = sh.getRange(row, col);
    cell.setValue(it.text);
    cell.setBackground(it.done ? (req.color || '#cccccc') : '#ffffff');
  });

  return { ok: true, col: col, reused: reused, conflict: conflict, rows: rows };
}

/** Читає вкладки «Програма» і «Дні». Рядкам без ID дає ID, щоб записи в апці не губилися. */
function readProgram(ss) {
  const p = ss.getSheetByName(PROGRAM_NAME);
  const d = ss.getSheetByName(DAYS_NAME);
  if (!p || !d) return { ok: true, missing: true };

  const pv = p.getDataRange().getDisplayValues();
  const ex = [];
  const head = pv[0] || [];
  let idCol = head.map(norm).indexOf('id');
  if (idCol < 0) idCol = 8;
  for (let i = 1; i < pv.length; i++) {
    const r = pv[i].slice();
    while (r.length < Math.max(head.length, idCol + 1)) r.push('');
    if (!String(r[0]).trim() && !String(r[1]).trim()) continue;
    if (!String(r[idCol]).trim()) {
      r[idCol] = 'x' + Utilities.getUuid().replace(/-/g, '').slice(0, 10);
      p.getRange(i + 1, idCol + 1).setValue(r[idCol]);
    }
    ex.push(r);
  }

  const dr = d.getDataRange();
  const dv = dr.getDisplayValues();
  const bg = dr.getBackgrounds();
  const dHead = dv[0] || [];
  const colorCol = dHead.map(norm).indexOf('колір');
  const days = [];
  for (let i = 1; i < dv.length; i++) {
    const r = dv[i].slice();
    if (!String(r[0]).trim()) continue;
    // колір: hex у клітинці або заливка цієї клітинки
    if (colorCol >= 0 && !/^#?[0-9a-f]{6}$/i.test(String(r[colorCol] || '').trim())) r[colorCol] = (bg[i] && bg[i][colorCol]) || '';
    days.push(r);
  }
  return { ok: true, daysHead: dHead, days: days, progHead: pv[0] || [], ex: ex };
}

/** Створює вкладки «Програма» і «Дні» зі стартової програми апки (лише якщо їх ще немає). */
function initProgram(ss, req) {
  if (!ss.getSheetByName(DAYS_NAME)) {
    const d = ss.insertSheet(DAYS_NAME);
    const rows = [req.daysHead].concat(req.days || []);
    const w = rows[0].length;
    d.getRange(1, 1, rows.length, w).setNumberFormat('@').setValues(rows);
    d.getRange(1, 1, 1, w).setFontWeight('bold');
    d.setFrozenRows(1);
    (req.days || []).forEach((r, i) => { if (/^#?[0-9a-f]{6}$/i.test(r[3])) d.getRange(i + 2, 4).setBackground(r[3]); });
    d.autoResizeColumns(1, w);
  }
  if (!ss.getSheetByName(PROGRAM_NAME)) {
    const p = ss.insertSheet(PROGRAM_NAME);
    const w = req.progHead.length;
    const rows = [req.progHead].concat(req.ex || []).map(r => { r = r.slice(0, w); while (r.length < w) r.push(''); return r; });
    p.getRange(1, 1, rows.length, w).setNumberFormat('@').setValues(rows);
    p.getRange(1, 1, 1, w).setFontWeight('bold');
    p.setFrozenRows(1);
    p.autoResizeColumns(1, w);
  }
  return { ok: true };
}

/** Нова вправа з апки: рядок у «Програму». Рядок у журналі з’явиться під час першого запису тренування. */
function addExercise(ss, req) {
  const p = ss.getSheetByName(PROGRAM_NAME);
  if (!p) return { ok: false, error: 'no_program', message: 'Немає вкладки «' + PROGRAM_NAME + '»' };
  const row = (req.row || []).map(v => v == null ? '' : String(v));
  if (!row[0] && !row[1]) return { ok: false, error: 'bad_row' };
  const lastCol = Math.max(p.getLastColumn(), 1);
  const head = p.getRange(1, 1, 1, lastCol).getDisplayValues()[0];
  const h = head.map(norm);
  const idCol = h.indexOf('id') >= 0 ? h.indexOf('id') : 8;
  const ids = p.getRange(1, idCol + 1, Math.max(p.getLastRow(), 1), 1).getDisplayValues().map(r => String(r[0]).trim());
  if (row[8] && ids.indexOf(row[8]) >= 0) return { ok: true, existed: true };
  let out;
  if (req.head && req.head.length) {
    // значення за назвами колонок (req.head[i] ↔ row[i]); відсутню колонку створюємо
    out = Array(head.length).fill('');
    req.head.forEach((name, i) => {
      if (row[i] === undefined || row[i] === '') return;
      let c = h.indexOf(norm(name));
      if (c < 0) {
        c = head.length; head.push(name); h.push(norm(name)); out.push('');
        if (c + 1 > p.getMaxColumns()) p.insertColumnsAfter(p.getMaxColumns(), c + 1 - p.getMaxColumns());
        p.getRange(1, c + 1).setValue(name).setFontWeight('bold');
      }
      out[c] = row[i];
    });
  } else {
    out = row.slice(0, 9);
    while (out.length < 9) out.push('');
  }
  const at = p.getLastRow() + 1;
  p.getRange(at, 1, 1, out.length).setNumberFormat('@').setValues([out]);
  return { ok: true, row: at };
}

/** Порядок вправ дня: ID через кому в колонці «Порядок» вкладки «Дні» (колонку створює, якщо її немає). */
function saveDayOrder(ss, req) {
  const d = ss.getSheetByName(DAYS_NAME);
  if (!d) return { ok: false, error: 'no_days' };
  const lastCol = Math.max(d.getLastColumn(), 1);
  const head = d.getRange(1, 1, 1, lastCol).getDisplayValues()[0].map(norm);
  let col = head.indexOf('порядок') + 1;
  if (!col) {
    col = lastCol + 1;
    if (col > d.getMaxColumns()) d.insertColumnsAfter(d.getMaxColumns(), col - d.getMaxColumns());
    d.getRange(1, col).setValue('Порядок').setFontWeight('bold');
  }
  const nums = d.getRange(1, 1, Math.max(d.getLastRow(), 1), 1).getDisplayValues().map(r => String(r[0]).trim());
  const row = nums.indexOf(String(req.num)) + 1;
  if (row < 2) return { ok: false, error: 'no_day' };
  d.getRange(row, col).setNumberFormat('@').setValue((req.order || []).join(', '));
  return { ok: true };
}

/** Дні вправи: оновлює колонку «Дні» у рядку вправи (шукає за ID) у вкладці «Програма». */
function setExerciseDays(ss, req) {
  const p = ss.getSheetByName(PROGRAM_NAME);
  if (!p) return { ok: false, error: 'no_program' };
  const v = p.getDataRange().getDisplayValues();
  const head = (v[0] || []).map(norm);
  const idCol = head.indexOf('id') >= 0 ? head.indexOf('id') : 8;
  const dCol = head.indexOf('дні') >= 0 ? head.indexOf('дні') : 3;
  for (let i = 1; i < v.length; i++) {
    if (String(v[i][idCol]).trim() === String(req.id)) {
      p.getRange(i + 1, dCol + 1).setNumberFormat('@').setValue(String(req.days || ''));
      return { ok: true, row: i + 1 };
    }
  }
  return { ok: false, error: 'no_exercise' };
}

/** Одне поле вправи («Налаштування» чи «Нотатка») у вкладці «Програма»; колонку створює, якщо її немає. */
function setExerciseField(ss, req) {
  const allowed = ['налаштування', 'нотатка'];
  const field = String(req.field || '');
  if (allowed.indexOf(norm(field)) < 0) return { ok: false, error: 'bad_field' };
  const p = ss.getSheetByName(PROGRAM_NAME);
  if (!p) return { ok: false, error: 'no_program' };
  const v = p.getDataRange().getDisplayValues();
  const head = (v[0] || []).map(norm);
  const idCol = head.indexOf('id') >= 0 ? head.indexOf('id') : 8;
  let col = head.indexOf(norm(field));
  if (col < 0) {
    col = head.length;
    if (col + 1 > p.getMaxColumns()) p.insertColumnsAfter(p.getMaxColumns(), col + 1 - p.getMaxColumns());
    p.getRange(1, col + 1).setValue(field).setFontWeight('bold');
  }
  for (let i = 1; i < v.length; i++) {
    if (String(v[i][idCol]).trim() === String(req.id)) {
      p.getRange(i + 1, col + 1).setNumberFormat('@').setValue(String(req.value || ''));
      return { ok: true };
    }
  }
  return { ok: false, error: 'no_exercise' };
}

/** Профіль і журнал ваги: вкладки «Профіль» (Поле | Назва | Значення) і «Вага» (Дата | Вага, кг | Талія, см). */
function saveProfile(ss, req) {
  const pr = ss.getSheetByName('Профіль') || ss.insertSheet('Профіль');
  const rows = [['Поле', 'Назва', 'Значення']].concat((req.rows || []).map(r => [String(r[0]), String(r[1]), String(r[2])]));
  pr.clearContents();
  pr.getRange(1, 1, rows.length, 3).setNumberFormat('@').setValues(rows);
  pr.getRange(1, 1, 1, 3).setFontWeight('bold');
  pr.setFrozenRows(1);
  const w = ss.getSheetByName('Вага') || ss.insertSheet('Вага');
  const ws = [['Дата', 'Вага, кг', 'Талія, см']].concat((req.weights || []).map(r => [String(r[0]), String(r[1]), String(r[2] || '')]));
  w.clearContents();
  w.getRange(1, 1, ws.length, 3).setNumberFormat('@').setValues(ws);
  w.getRange(1, 1, 1, 3).setFontWeight('bold');
  w.setFrozenRows(1);
  return { ok: true };
}

function readProfile(ss) {
  const pr = ss.getSheetByName('Профіль'), w = ss.getSheetByName('Вага');
  if (!pr) return { ok: true, rows: null };
  const rows = pr.getDataRange().getDisplayValues().slice(1);
  const weights = w ? w.getDataRange().getDisplayValues().slice(1).filter(r => r[0]) : [];
  return { ok: true, rows: rows, weights: weights };
}

function sameDate(h, iso) {
  const m = String(h || '').trim().match(/^(\d{1,2})[\/.\-](\d{1,2})[\/.\-](\d{4})$/);
  if (!m || !iso) return false;
  const p = iso.split('-');
  return +m[1] === +p[2] && +m[2] === +p[1] && +m[3] === +p[0];
}

function norm(t) {
  return String(t == null ? '' : t).trim().toLowerCase().replace(/\s+/g, ' ');
}

function json(o) {
  return ContentService.createTextOutput(JSON.stringify(o)).setMimeType(ContentService.MimeType.JSON);
}
