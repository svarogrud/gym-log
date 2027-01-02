package app.gymlog.wear

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

private val ACCENT = Color(0xFFE84A1F)
private val GREEN = Color(0xFF3DBE6A)
private val MUTED = Color(0xFF9AA0A6)
private val BOX = Color(0xFF22262D)

class MainActivity : ComponentActivity() {
    private lateinit var api: Api
    private val io = Mutex()

    private var screen by mutableStateOf("loading")     // login, loading, none, workout
    private var w by mutableStateOf<Workout?>(null)
    private var ver by mutableIntStateOf(0)             // змінюється після кожної зміни w
    private var err by mutableStateOf("")
    private var sel by mutableStateOf<String?>(null)    // вибрана коліщатком вправа (null — активна)
    private var lastLocal = 0L                          // коли востаннє змінили тут (щоб опитування не затерло)
    private var lang = if (Locale.getDefault().language == "uk") "uk" else "en"

    private fun t(uk: String, en: String) = if (lang == "uk") uk else en

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        api = Api(this)
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(ActivityResultContracts.RequestPermission()) {}.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        screen = if (api.signedIn) "loading" else "login"
        setContent { MaterialTheme { Root() } }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                Rest.clearNotice(this@MainActivity)
                while (true) {
                    if (api.signedIn && System.currentTimeMillis() - lastLocal > 4000) load()
                    delay(6000)
                }
            }
        }
    }

    private suspend fun load() = io.withLock {
        try {
            val live = withContext(Dispatchers.IO) { api.getDoc("kv/live") }
            if (live?.j == null) { screen = "none"; w = null; return@withLock }
            val probe = Workout.parse(live.j, null)
            val doc = withContext(Dispatchers.IO) { api.getDoc("s/" + probe.key) }
            val useDoc = doc != null && !doc.del && doc.j != null && doc.u >= probe.updated
            val nw = Workout.parse(live.j, if (useDoc) doc!!.j else null)
            lang = if (nw.lang == "en") "en" else "uk"
            val today = LocalDate.now().toString()
            if (System.currentTimeMillis() - lastLocal <= 4000) return@withLock
            if (nw.finished || !nw.key.startsWith(today)) { screen = "none"; w = null; return@withLock }
            val old = w
            w = nw; ver++; screen = "workout"; err = ""
            if (old == null || old.restEnd() != nw.restEnd()) Rest.schedule(this, nw.restEnd(), t("Відпочинок закінчено", "Rest is over"))
        } catch (e: Api.HttpError) {
            if (e.code == 400 || e.code == 401) { if (e.body.contains("TOKEN") || e.code == 401) { api.signOut(); screen = "login" } }
            err = t("Помилка ", "Error ") + e.code
        } catch (e: Exception) {
            err = t("Немає зв'язку", "No connection")
        }
    }

    private fun change(f: (Workout, Long) -> Unit) {
        val cw = w ?: return
        val now = System.currentTimeMillis()
        f(cw, now); ver++; lastLocal = now
        Rest.schedule(this, cw.restEnd(), t("Відпочинок закінчено", "Rest is over"))
        val j = cw.json(); val u = cw.updated; val key = cw.key
        lifecycleScope.launch {
            io.withLock {
                try { withContext(Dispatchers.IO) { api.putDoc("s/$key", j, u) }; err = "" }
                catch (e: Exception) { err = t("Не збережено — перевірте зв'язок", "Not saved — check connection") }
            }
        }
    }

    @Composable
    private fun Root() {
        Scaffold(timeText = { TimeText() }) {
            when (screen) {
                "login" -> Login()
                "workout" -> Main()
                "none" -> Msg(t("Відкрийте тренування на телефоні", "Open a workout on the phone"))
                else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
    }

    @Composable
    private fun Msg(text: String) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, textAlign = TextAlign.Center, fontSize = 15.sp)
            Spacer(Modifier.height(10.dp))
            CompactChip(onClick = { screen = "loading"; lifecycleScope.launch { load() } }, label = { Text(t("Оновити", "Refresh")) })
            if (err.isNotEmpty()) Text(err, color = MUTED, fontSize = 11.sp, textAlign = TextAlign.Center)
        }
    }

    @Composable
    private fun Field(value: String, onChange: (String) -> Unit, hint: String, password: Boolean) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(BOX).padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (value.isEmpty()) Text(hint, color = MUTED, fontSize = 14.sp)
            BasicTextField(value, onChange, singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                cursorBrush = SolidColor(ACCENT),
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else KeyboardType.Email),
                modifier = Modifier.fillMaxWidth())
        }
    }

    @Composable
    private fun Login() {
        var em by remember { mutableStateOf(api.email) }
        var pw by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item { Text("Gym Log", fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            item { Text(t("Пошта й пароль з апки (⚙ → Годинник)", "Email and password from the app (⚙ → Watch)"), color = MUTED, fontSize = 11.sp, textAlign = TextAlign.Center) }
            item { Field(em, { em = it.trim() }, "Email", false) }
            item { Field(pw, { pw = it }, t("Пароль", "Password"), true) }
            item {
                Button(onClick = {
                    if (busy) return@Button
                    busy = true; err = ""
                    lifecycleScope.launch {
                        try { withContext(Dispatchers.IO) { api.signIn(em, pw) }; screen = "loading"; load() }
                        catch (e: Api.HttpError) { err = if (e.body.contains("INVALID")) t("Неправильна пошта або пароль", "Wrong email or password") else t("Помилка ", "Error ") + e.code }
                        catch (e: Exception) { err = t("Немає зв'язку", "No connection") }
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth(0.8f).height(44.dp), colors = ButtonDefaults.buttonColors(backgroundColor = ACCENT)) {
                    Text(if (busy) "…" else t("Увійти", "Sign in"), fontWeight = FontWeight.Bold)
                }
            }
            if (err.isNotEmpty()) item { Text(err, color = ACCENT, fontSize = 12.sp, textAlign = TextAlign.Center) }
        }
    }

    private fun mmss(sec: Long): String { val s = if (sec < 0) 0 else sec; return "%d:%02d".format(s / 60, s % 60) }
    private fun fw(x: Double): String = if (x % 1.0 == 0.0) x.toLong().toString() else x.toString()

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun Main() {
        val cw = w ?: return
        @Suppress("UNUSED_VARIABLE") val v = ver
        var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
        val haptic = LocalHapticFeedback.current
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        var acc by remember { mutableFloatStateOf(0f) }

        val vis = cw.visible()
        val active = cw.activeId()
        val id = sel?.takeIf { s -> vis.any { it.id == s } } ?: active
        val item = vis.firstOrNull { it.id == id }
        val pos = vis.indexOfFirst { it.id == id }

        Column(
            Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 10.dp)
                .onRotaryScrollEvent { e ->
                    acc += e.verticalScrollPixels
                    if (kotlin.math.abs(acc) > 40f && vis.isNotEmpty()) {
                        val step = if (acc > 0) 1 else -1; acc = 0f
                        val i = ((if (pos < 0) 0 else pos) + step).coerceIn(0, vis.size - 1)
                        sel = vis[i].id
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    true
                }
                .focusRequester(focus).focusable(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // таймер: відпочинок (помаранчевий), підхід (зелений) або прогрес
            val re = cw.restEnd(); val ss = cw.setStart()
            when {
                re > 0 && now < re + 15 * 60000 -> Text(if (now < re) mmss((re - now + 999) / 1000) else "+" + mmss((now - re) / 1000),
                    color = ACCENT, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                ss > 0 && now - ss < 15 * 60000 -> Text(mmss((now - ss) / 1000), color = GREEN, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                else -> Text("${cw.totalDone()} / ${cw.totalSets()}", color = MUTED, fontSize = 16.sp)
            }
            if (item == null) {
                Spacer(Modifier.height(6.dp))
                Text(t("Усі підходи зроблено", "All sets done"), fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(t("Завершіть на телефоні", "Finish on the phone"), color = MUTED, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                HoldUndo(cw)
                return@Column
            }
            val i = cw.nextSetIndex(item.id)
            Text((if (item.code.isNotEmpty()) item.code + " · " else "") + item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (i < 0) t("готово ✓", "done ✓") else
                    t("Підхід ", "Set ") + "${i + 1}/${cw.total(item.id)} · ${cw.repsOf(item.id, i)} × ${fw(cw.weightOf(item.id, i))} " + t("кг", "kg"),
                color = MUTED, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HoldUndo(cw)
                // «Готово» — велика кнопка
                Box(Modifier.size(82.dp).clip(CircleShape).background(if (i < 0) BOX else ACCENT)
                    .combinedClickable(enabled = i >= 0, onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        change { x, n -> val nx = x.markDone(item.id, n); sel = nx }
                    }), contentAlignment = Alignment.Center) {
                    Text(if (i < 0) "✓" else "${cw.repsOf(item.id, i)}", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                val nextLabel = when {
                    ss > 0 && now - ss < 15 * 60000 -> t("Сховати", "Hide")
                    re > 0 && now < re + 15 * 60000 -> t("Далі", "Next")
                    else -> t("Старт", "Start")
                }
                Box(Modifier.size(50.dp).clip(CircleShape).border(2.dp, MUTED, CircleShape)
                    .combinedClickable(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        change { x, n -> x.next(item.id, n); sel = null }
                    }), contentAlignment = Alignment.Center) {
                    Text(nextLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text((if (sel != null && sel != active) "◆ " else "") + "${pos + 1}/${vis.size}" + (if (err.isNotEmpty()) " · $err" else ""),
                color = if (err.isNotEmpty()) ACCENT else MUTED, fontSize = 10.sp, maxLines = 1)
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun HoldUndo(cw: Workout) {
        val haptic = LocalHapticFeedback.current
        Box(Modifier.size(40.dp).clip(CircleShape).border(2.dp, BOX, CircleShape)
            .combinedClickable(
                onClick = { Toast.makeText(this@MainActivity, t("Утримуйте, щоб скасувати останній підхід", "Hold to undo the last set"), Toast.LENGTH_SHORT).show() },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    change { x, n -> x.undoLast(n); sel = null }
                }), contentAlignment = Alignment.Center) {
            Text("↶", fontSize = 18.sp, color = MUTED)
        }
    }
}
