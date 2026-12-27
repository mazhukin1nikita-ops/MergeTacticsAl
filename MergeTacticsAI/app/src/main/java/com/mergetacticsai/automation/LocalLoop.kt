package com.mergetacticsai.automation

import android.graphics.Bitmap
import com.mergetacticsai.accessibility.GestureController
import com.mergetacticsai.ai.Point
import com.mergetacticsai.capture.ScreenCaptureService
import com.mergetacticsai.strategy.CardMemory
import com.mergetacticsai.strategy.AdaptivePlanner
import com.mergetacticsai.strategy.Env
import com.mergetacticsai.strategy.Kind
import com.mergetacticsai.strategy.Line
import com.mergetacticsai.strategy.ContextEvaluator
import com.mergetacticsai.strategy.MatchupInput
import com.mergetacticsai.strategy.UpgradeContext
import com.mergetacticsai.strategy.UpgradeRules
import com.mergetacticsai.odds.OddsParams
import com.mergetacticsai.adapt.Seen
import com.mergetacticsai.journal.JournalWriter
import com.mergetacticsai.sell.SellStore
import com.mergetacticsai.odds.tiersOf
import com.mergetacticsai.strategy.BenchUnit
import com.mergetacticsai.strategy.Brain
import com.mergetacticsai.strategy.Hand
import com.mergetacticsai.strategy.Turn
import com.mergetacticsai.strategy.Build
import com.mergetacticsai.strategy.CycleStrategy
import com.mergetacticsai.strategy.ShopCard
import com.mergetacticsai.strategy.CostCache
import com.mergetacticsai.map.HexCell
import com.mergetacticsai.map.PlacedUnit
import com.mergetacticsai.strategy.HexGrid
import com.mergetacticsai.strategy.PositionContext
import com.mergetacticsai.strategy.PositionEngine
import com.mergetacticsai.strategy.toGrid
import com.mergetacticsai.strategy.toHex
import com.mergetacticsai.strategy.PlaceGate
import com.mergetacticsai.strategy.SwapPlanner
import com.mergetacticsai.strategy.FieldFixer
import com.mergetacticsai.strategy.FightCheck
import com.mergetacticsai.strategy.FightUnit
import com.mergetacticsai.strategy.FoeBook
import com.mergetacticsai.strategy.Formation
import com.mergetacticsai.strategy.ItemBook
import com.mergetacticsai.map.HexMap
import com.mergetacticsai.strategy.LineSwap
import com.mergetacticsai.strategy.LineUnit
import com.mergetacticsai.strategy.LineUp
import com.mergetacticsai.strategy.Lookahead
import com.mergetacticsai.strategy.LoopKnowledge
import com.mergetacticsai.strategy.MetaAdvisor
import com.mergetacticsai.strategy.MetaTeam
import com.mergetacticsai.strategy.SelfCheck
import com.mergetacticsai.strategy.SpinAction
import com.mergetacticsai.strategy.SpinCard
import com.mergetacticsai.strategy.SpinPlanner
import com.mergetacticsai.strategy.SpinUnit
import com.mergetacticsai.vision.BarScanner
import com.mergetacticsai.vision.DigitReader
import com.mergetacticsai.vision.Rivals
import com.mergetacticsai.vision.UnitPopup
import com.mergetacticsai.vision.ScreenState
import com.mergetacticsai.strategy.TraitEngine
import com.mergetacticsai.vision.OcrReader
import com.mergetacticsai.vision.PixelOps
import com.mergetacticsai.vision.TraitIcons
import com.mergetacticsai.vision.ScreenRegions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Автономный режим без API. Стратегия «круга»: дешёвые с парой → слияние до 2★ → продажа 2★ вне сборки.
 * Решения принимаются по картинке:
 * доступность карточки = не затемнена; объединение = зелёная стрелка над карточкой;
 * результат покупки = картинка карточки изменилась; результат выставления/продажи = слот скамейки опустел.
 */
class LocalLoop(
    private val controller: AgentController,
    private val perms: () -> Permissions,
    private val screen: () -> Pair<Int, Int>,
    private val log: (String) -> Unit,
    private val frame: () -> Bitmap? = { ScreenCaptureService.captureFrame() },
    private val ocr: OcrReader = OcrReader(),
    private val knowledge: () -> LoopKnowledge = { LoopKnowledge.EMPTY },
    private val onUnknownCard: (Long, Bitmap) -> Unit = { _, b -> b.recycle() },
    private val position: () -> PositionContext = { PositionContext() },
    /** Настройки с экрана «Вероятности»: доход, число раундов, места в магазине — по ним бот оценивает сценарии. */
    private val oddsParams: () -> OddsParams = { OddsParams() },
    /** Поправки покупки от анализа соперников (пусто — не влияет). */
    private val adaptBias: () -> Map<String, Double> = { emptyMap() },
    /** Вызывается в начале каждого раунда. */
    private val onRound: (Int) -> Unit = {},
    /** Журнал решений: что бот сделал, почему и чем кончилось. */
    private val journal: JournalWriter? = null,
    /** Статистика способов продажи с поля: по ней удалитель ставит вперёд тот, что чаще срабатывает. */
    private val sellStore: SellStore? = null,
    /** Кадр расстановки — для сбора обучающих картинок. Картинку не сохраняет у себя: после шага она освобождается. */
    private val onTrainingFrame: (Bitmap) -> Unit = {},
    /** Самому нажимать «Выйти» и «Играть ещё» после катки. */
    private val playOn: () -> Boolean = { true },
    /** Новый стратег ([Brain]) или прежние правила версии 0.12.0. */
    private val newBrain: () -> Boolean = { true },
) {
    private companion object { val NO_ARROWS = listOf(false, false, false); const val FOREIGN = "foreign"; const val UNKNOWN = "?"; const val FAST_DRAG = 130L; /** Столько стоит самая дорогая карточка. */ const val RICH = 5 }
    private var mergeCount = 0
    private var mergeRound = -1
    private class Held(val sig: Long?, val cost: Int?, val trait: String?, val troopId: String?, val boughtAt: Long = 0L)
    private class PendingBuy(val index: Int, val sig: Long, val cost: Int?, val trait: String?, val troopId: String?, val at: Long, val jid: Long = -1L, val arrow: Boolean = false,
        /** Три карточки магазина в момент нажатия. Пока новые вылетают, отпечатки портретов пляшут, а имена читаются верно. */
        val ids: List<String>? = null, val early: Boolean = false, /** Сразу за нажатием ушла продажа: магазин прячет и она, поэтому верим только новым карточкам. */ var combo: Boolean = false)
    private class PendingPlace(val slot: Int, val cell: Int, val at: Long, val unit: PlacedUnit? = null, val soft: Boolean = false)
    /** [rich] — денег хватает и без этой продажи: следующую карточку берём, не дожидаясь, пока слот опустеет на экране. */
    private class PendingSell(val slot: Int, val at: Long, val held: Held?, val jid: Long = -1L, val rich: Boolean = false)
    /** Лишнее войско уходит с поля на свободный слот скамейки (когда она не полная). */
    private class PendingSwap(val slot: Int, val cell: Int, val at: Long, val inn: PlacedUnit, val out: PlacedUnit?)
    private class PendingFieldSell(val cell: Int, val at: Long, val name: String, val jid: Long)

    private class PendingBoardMove(val cell: Int, val slot: Int, val at: Long, val unit: PlacedUnit, /** Уводим хозяина кинжала, чтобы кинжал вернулся в запас. */ val dagger: Boolean = false)
    /** Боец сборки стоит не на своей клетке по карте — переставляем. */
    private class PendingRelocate(val from: Int, val to: Int, val at: Long, val unit: PlacedUnit)

    /** Краткий статус распознавания для главного экрана. */
    data class Info(val inMatch: Boolean = false, val deploy: Boolean = false, val bench: Int = 0, val bought: Int = 0)
    private val _info = MutableStateFlow(Info())
    val info: StateFlow<Info> = _info

    private var job: Job? = null
    private val active = setOf(AgentState.ANALYZING, AgentState.WAITING_FOR_BATTLE)
    private val memory = CardMemory()
    private val costs = CostCache()
    /** Отпечаток карточки → (сколько раз пробовали прочитать цену, когда в последний раз). */
    private val costTries = HashMap<Long, Pair<Int, Long>>()
    private var pendingBuy: PendingBuy? = null
    private var pendingPlace: PendingPlace? = null
    private var pendingSwap: PendingSwap? = null
    /** За столько игра меняет войска местами: на записи 0.25.0 хватило 0,4 с. */
    private val SWAP_MS = 400L
    /** Сколько раз подряд обмен перетаскиванием не вышел: после двух меняем по-старому, через продажу. */
    private var swapMiss = 0
    private val swappedIn = HashSet<Pair<String, Int>>()
    private var pendingSell: PendingSell? = null
    private var pendingBoardMove: PendingBoardMove? = null
    private var pendingFieldSell: PendingFieldSell? = null
    /** Сколько раз не вышло продать войско с этой клетки: после трёх неудач до конца раунда её не трогаем. */
    private val fieldSellFails = HashMap<Int, Int>()
    private var pendingRelocate: PendingRelocate? = null
    private var relocFails = 0
    private var lastRelocAt = 0L
    private var tacticalMoveRound = -1
    private val relocGiveUp = mutableSetOf<Pair<Int, Int>>()
    private var swapFails = 0
    private var lastSwapAt = 0L
    private var noVictimLogAt = 0L
    /** Поле, скорее всего, полное: выставление не удалось, а счётчик «N/M» прочитать не получилось. */
    private var boardFullHint = false
    /** Сразу после продажи с поля счётчик на экране ещё показывает старое значение — до этого момента его игнорируем. */
    private var ignoreFullUntil = 0L
    private val badCells = mutableSetOf<Int>()
    /** Кого бот сам выставил на поле: индекс клетки в [HexGrid.cells] → войско. Нужен позиционному ИИ. */
    private val board = HashMap<Int, PlacedUnit>()
    private val placeGate = PlaceGate()
    private val pairSince = HashMap<Pair<Int, Int>, Long>()
    private val mergeTries = HashMap<Pair<Int, Int>, Int>()
    private val matchCache = HashMap<Long, String?>()
    private var buyFails = 0
    private var sellFails = 0
    private var counter: Pair<Int, Int>? = null
    private var counterAt = 0L
    private var lastOrb: Point? = null
    private var orbRepeat = 0
    private var lastDebug = 0L
    private var wasDeploy = false
    private var deployFrames = 0
    private var arenaAt = 0L
    private var lastSeen = ""
    private var lastDeployAt = 0L
    private var prevBench = BooleanArray(5)
    private val held = arrayOfNulls<Held>(5)
    private val ownedSigs = mutableListOf<Pair<Long, String>>()
    private var autoBuild = Build(emptySet())
    private var metaTeam: MetaTeam? = null
    private var recentBuy: PendingBuy? = null
    private var shopSeen: LongArray? = null
    private var blockedCard: Long? = null
    private var lastTried: Long? = null
    private var boughtShop: LongArray? = null
    private var boughtIds: List<String>? = null

    /**
     * Через сколько миллисекунд после покупки можно нажимать снова. Имена новых карточек видны уже на первом кадре, а бот ждал, пока
     * закончится анимация, — до 0,4 с на каждой прокрутке. Предел у телефона свой: нажатие не прошло — ждём дольше, проходят подряд — пробуем раньше.
     */
    private var earlyMs = 500f
    private var lastBuyTapAt = 0L
    /** Отпечаток спокойной карточки: по нему бот помнит, что купил, даже если нажал во время анимации. */
    private val calmSig = HashMap<String, Long>()
    /** Купленное войско ещё летит на скамейку или сливается: на экране его пока нет. */
    private var flying: PendingBuy? = null

    /** Модификатор катки — по значку справа от магазина. */
    private var mod = com.mergetacticsai.strategy.Mod.NONE
    private var modSeen = com.mergetacticsai.strategy.Mod.NONE
    private var modVotes = 0
    private var modLookAt = 0L
    private var modLogged = false
    /** В этом раунде уже покупали. */
    private var boughtRound = false
    /** Особая клетка этого раунда (невидимка или проклятая). */
    private var tile: Int? = null
    private var tileVotes = 0
    private var tileLookAt = 0L
    private var tileLooks = 0
    /** Сколько раз за раунд решали, кому стоять на особой клетке. */
    private var tileDone = 0
    /** Полезная клетка: 1 — пружина, 2 — невидимость, 0 — вредная или никакой. */
    private fun tileKind() = when (mod) { com.mergetacticsai.strategy.Mod.TILE_TRAINING -> 1; com.mergetacticsai.strategy.Mod.INVISIBILITY_TILE -> 2; else -> 0 }
    /** Где здание из режима «Здания — тренировка»: клетка или 100 + слот, 0 — его нет. Его не продаём и места бойца за ним не считаем. */
    private var building = 0
    /** Сколько 2★ продано за катку: «Торговля — тренировка» платит за первые три. */
    private var trades = 0
    private fun traded(stars: Int, name: String? = null) {
        if (stars > 0) com.mergetacticsai.record.ScreenRecorder.note("ПРОДАНО $stars★ ${name?.let { knowledge().troops[it]?.name } ?: "войско"}")
        regrets.sold(name, stars, hhmmss())
        if (mod == com.mergetacticsai.strategy.Mod.TRADE_TRAINING && stars == 2 && ++trades <= 3) log("Продажа 2★ №$trades: ждём сферу, в ней ${trades + 1} капли")
    }

    /** Чучела на скамейке и на поле. Места бойца чучело не занимает: у топ-игроков на записях 6/6 бойцов и чучело впереди. */
    private val dummyBench = mutableSetOf<Int>()
    private val dummyCells = mutableSetOf<Int>()
    private var dummyTries = 0
    private var dummyAt = 0L

    /** Имена всех трёх карточек или null, если хоть одну не узнать. Закрытая карточка — «?». */
    private fun shopIds(bmp: Bitmap, k: LoopKnowledge): List<String>? {
        val m = k.matcher ?: return null; val out = ArrayList<String>(3)
        for (i in 0..2) out += if (i == 2 && mod == com.mergetacticsai.strategy.Mod.MYSTERY_SHOP) "?" else m.match(bmp, i) ?: return null
        return out
    }

    /** Сколько прошло между двумя последними нажатиями на карточки: только близкие нажатия что-то говорят о пределе телефона. */
    private var buyGap = 0f
    private fun tapped() { purse.reset(); val t = System.currentTimeMillis(); buyGap = (t - lastBuyTapAt).toFloat().coerceAtMost(5000f); lastBuyTapAt = t }
    // Между «можно» и самим нажатием проходит ещё 0,1–0,2 с на чтение экрана. Раньше засчитывались только нажатия впритык, и пауза застряла на 0,78 с.
    private fun onTime() { if (buyGap < earlyMs + 260f) earlyMs = (earlyMs - 4f).coerceAtLeast(400f) }
    private fun tooEarly() {
        // На записи 0.18.0 покупки не прошли и через 0,88–0,94 с, а с 0,65 с проходили: такие промахи от паузы не зависят.
        if (buyGap < 750f) earlyMs = (earlyMs + 60f).coerceAtMost(700f)
        com.mergetacticsai.record.ScreenRecorder.note("Нажал рано (${buyGap.toInt()} мс после прошлой покупки): теперь жду ${earlyMs.toInt()} мс")
    }

    private fun readMod(bmp: Bitmap, now: Long) {
        if (now - modLookAt < (if (modVotes < 3) 110 else if (mod == com.mergetacticsai.strategy.Mod.NONE) 300 else 4000)) return
        modLookAt = now
        val m = com.mergetacticsai.vision.ModEye.read(bmp) ?: return
        if (m.first == modSeen) modVotes++ else { modSeen = m.first; modVotes = 1 }
        // «Незнаком» говорим не сразу: значок может ещё проявляться.
        if (modVotes == (if (modSeen == com.mergetacticsai.strategy.Mod.NONE) 8 else 3) && (!modLogged || (mod != modSeen && modSeen != com.mergetacticsai.strategy.Mod.NONE))) {
            mod = modSeen; modLogged = true; fight.mod = mod
            log(if (mod == com.mergetacticsai.strategy.Mod.NONE) "Модификатор мне незнаком: играю как обычно" else "Модификатор «${mod.title}»: ${mod.plan}")
            if (knowledge().placeSel.isEmpty()) log("Основная сборка: " + Brain.PRO.joinToString(", ") { knowledge().troops[it]?.name ?: it })
        }
    }

    /** Когда бот впервые увидел магазин в этой катке: первую покупку придерживаем, пока не узнан модификатор. На записи 0.17.0 бесплатной ушла карточка за 3, хотя рядом лежала за 5. */
    private var shopSince = 0L
    /** Первая покупка раунда, пока значок модификатора незнаком: если войско сразу пришло 2★, это «Первый выбор». */
    private var firstBuy: PendingBuy? = null
    private var firstVotes = 0
    private fun guessMod(bench: BooleanArray, stars: IntArray, now: Long) {
        val f = firstBuy ?: return
        if (mod != com.mergetacticsai.strategy.Mod.NONE || !modLogged || now - f.at !in 700..4000) return
        val two = (0 until 5).any { bench[it] && held[it]?.troopId == f.troopId && stars[it] == 2 } || board.any { (ix, u) -> u.troopId == f.troopId && fieldNow[HexGrid.cells[ix].toHex()] == 2 }
        if (!two) return
        if (++firstVotes < 4) return
        mod = com.mergetacticsai.strategy.Mod.FIRST_CHOICE; fight.mod = mod; firstBuy = null
        log("Первая покупка пришла сразу 2★ — это «${mod.title}»: ${mod.plan}")
    }

    /** Здоровье меняется только после боя и не больше чем на число врагов плюс один. Капля, пролетая над цифрой «10», закрывает ноль: на записи 0.21.0 бот восемь раз прочитал «1». */
    private var hpSeen = 0
    private var hpVotes = 0
    private fun trustHp(v: Int) {
        if (v == ownHp) { hpVotes = 0; return }
        if (ownHp > 0 && v < ownHp && ownHp - v > minOf(8, FoeBook.cap(roundNo.coerceAtLeast(1)) + 3)) return
        if (v == hpSeen) hpVotes++ else { hpSeen = v; hpVotes = 1 }
        if (hpVotes >= 2) { ownHp = v; hpVotes = 0 }
    }

    /** Свойства чучела, биты: их видно в столбце слева, когда у наших войск такого свойства нет. */
    private var gift = 0
    private val giftVotes = IntArray(12)
    private var giftAt = 0L
    /** Метка, которую мы выбрали в награду, и войско, на котором она висит. */
    private var emblem = -1
    private var emblemOn: String? = null
    private fun traitOf(t: Int) = com.mergetacticsai.strategy.Rewards.TRAIT.getValue(com.mergetacticsai.map.S12.T.values()[t])
    private fun readGift(bmp: Bitmap, occ: List<Boolean>, now: Long) {
        if (dummyCells.isEmpty() || now - giftAt < 600) return
        giftAt = now
        // Считаем, только когда каждое войско на поле узнано: иначе его свойства припишем чучелу.
        val own = IntArray(12); val seen = HashSet<Int>()
        for (ix in occ.indices) if (occ[ix] && ix !in dummyCells) { val u = s12(board[ix]?.troopId) ?: return; if (seen.add(u)) { val t = com.mergetacticsai.map.S12.troops[u]; own[t.a.ordinal]++; own[t.b.ordinal]++ } }
        if (emblem >= 0 && board.any { (ix, u) -> occ[ix] && u.troopId == emblemOn }) own[emblem]++
        val p = com.mergetacticsai.vision.TraitPanel.read(bmp) ?: return
        // Панель отстаёт от поля: у каждого своего войска свойства уже должны быть видны.
        if ((0 until 12).any { own[it] > 0 && p[it] == 0 }) return
        val was = gift
        for (t in 0 until 12) {
            if (p[t] > minOf(own[t], 2)) { if (giftVotes[t] < 6) giftVotes[t]++ } else if (own[t] < 2) giftVotes[t] = (giftVotes[t] - 1).coerceAtLeast(0)
            if (giftVotes[t] >= 4) gift = gift or (1 shl t) else if (giftVotes[t] == 0) gift = gift and (1 shl t).inv()
        }
        if (gift != was && gift != 0) log("Свойства чучела: " + (0 until 12).filter { gift shr it and 1 == 1 }.joinToString(", ") { traitOf(it) } + " — достраиваю их войсками")
    }

    private val owned = mutableSetOf<String>()
    private val loggedUnknown = mutableSetOf<Long>()

    // ---- адаптивная стратегия: прокачка, отказ от маловероятного, альтернатива, запас эликсира, смена сборки
    /** Номер текущего раунда матча: растёт каждый раз, когда начинается расстановка. */
    private var roundNo = 0
    /** Номер раунда для других частей приложения. */
    val round: Int get() = roundNo
    /** Сколько копий каждого войска у нас сейчас (скамейка и поле, без 3★) и что стоит на поле. Нужны анализу соперников. */
    @Volatile var ownCopies: Map<String, Int> = emptyMap(); private set
    @Volatile var ownBoard: List<Seen> = emptyList(); private set
    /** Войска, дособирать которые бот бросил (накапливается за матч, чтобы не покупать и не продавать по кругу). */
    private val abandoned = mutableSetOf<String>()
    private var elixirCache: Pair<Int, Long>? = null
    private var lastPivotAt = 0L
    private var lastPlan = ""
    private var lastPlanAt = 0L
    private var lastEvalAt = 0L
    /** Когда последний раз видели матч: бой скрывает скамейку, поэтому «не в матче» дольше 100 с — это уже другой матч. */
    private var lastInMatchAt = 0L
    private var lastRoundAt = 0L
    private var elixirTryAt = 0L
    private var elixirRawLogAt = 0L
    private var lastSaveLogAt = 0L
    /** Сколько чужих войск (не выставленных ботом) снято с поля в этом раунде. */
    private var foreignRemoved = 0
    private var orbLookAt = 0L
    private var orbSeen: Point? = null
    private val orbTapTimes = ArrayDeque<Long>()
    private var orbPauseLogAt = 0L
    private var lastFaultMsg = ""
    private var lastFaultAt = 0L

    fun stop() { job?.cancel(); job = null; runCatching { com.mergetacticsai.record.ScreenRecorder.finish() } }

    fun start(scope: CoroutineScope) {
        stop()
        memory.clear(); pendingBuy = null; pendingPlace = null; pendingSell = null; pendingSwap = null; swapMiss = 0
        costTries.clear(); swapFails = 0; lastSwapAt = 0L; noVictimLogAt = 0L; boardFullHint = false; ignoreFullUntil = 0L
        tacticalMoveRound = -1
        pendingFieldSell = null; fieldSellFails.clear()
        pendingBoardMove = null; pendingRelocate = null; relocFails = 0; lastRelocAt = 0L; relocGiveUp.clear()
        badCells.clear(); board.clear(); placeGate.reset(); pairSince.clear(); mergeTries.clear(); matchCache.clear()
        buyFails = 0; sellFails = 0; counter = null
        lastOrb = null; orbRepeat = 0; wasDeploy = false; glowBench = false; mergesDone = 0; roundSeen = 0
        prevBench = BooleanArray(5); held.fill(null); recentBuy = null
        ownedSigs.clear(); autoBuild = Build(emptySet()); metaTeam = null
        owned.clear(); loggedUnknown.clear()
        roundNo = 0; abandoned.clear(); elixirCache = null; lastPivotAt = 0L; lastPlan = ""; lastPlanAt = 0L; lastEvalAt = 0L
        lastInMatchAt = 0L; lastRoundAt = 0L; elixirTryAt = 0L; foreignRemoved = 0; orbTapTimes.clear()
        _info.value = Info()
        job = scope.launch(Dispatchers.Default) { loop() }
    }

    private suspend fun loop() {
        while (true) {
            delay(Timing.loopDelayMs)
            val st = controller.state.value
            if (st !in active) {
                if (st == AgentState.STOPPED || st == AgentState.ERROR) break
                continue
            }
            if (!perms().capture) {
                log("Захват экрана потерян — остановка")
                controller.transition(AgentState.ERROR); break
            }
            val bmp = frame() ?: continue
            runCatching { com.mergetacticsai.record.ScreenRecorder.onFrame(bmp) }
            try {
                step(bmp)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                log("Ошибка шага: ${e.message}"); delay(1000)
                val fm = e.message ?: e.javaClass.simpleName
                val fnow = System.currentTimeMillis()
                if (fm != lastFaultMsg || fnow - lastFaultAt > 10000) {
                    lastFaultMsg = fm; lastFaultAt = fnow
                    com.mergetacticsai.util.FaultLog.add("Ошибка шага бота: $fm", controller.state.value.name, "цикл продолжил работу")
                }
            } finally {
                bmp.recycle()
            }
        }
    }

    private inline fun act(block: () -> Boolean): Boolean {
        if (!controller.transition(AgentState.PLANNING)) return false
        if (!controller.transition(AgentState.EXECUTING)) { controller.transition(AgentState.ANALYZING); return false }
        val ok = block()
        controller.transition(AgentState.ANALYZING)
        return ok
    }

    /** Сферы: с эликсиром — всегда, остальные — в расстановке. */
    private var spheres = emptyList<Point>()
    private var sphereLookAt = 0L
    private var sphereRuns = 0
    private var sphereTapAt = 0L
    private var sphereTries = 0
    private var sphereRestUntil = 0L
    /** На поле лежит награда, а скамейка полная: сначала надо освободить слот. */
    private var slotWanted = false

    /**
     * Шар с вопросом — награда, которой не хватило места на скамейке: войско 3★, чучело. Лежит, пока не нажмёшь, а на полной скамейке игра
     * отвечает «Скамейка заполнена». На записи 0.14.0 так пролежал до конца катки Мушкетёр 3★.
     */
    private suspend fun handleSphere(bmp: Bitmap): Boolean {
        val now = System.currentTimeMillis()
        if (now - sphereLookAt >= 140) {
            sphereLookAt = now
            val s = PixelOps.findSpheres(bmp)
            sphereRuns = if (s.isNotEmpty() && s.any { p -> spheres.any { abs(it.x - p.x) < 0.015f && abs(it.y - p.y) < 0.01f } }) sphereRuns + 1 else 0
            spheres = s
        }
        if (sphereRuns < (if (wasDeploy) 1 else 3) || now < sphereRestUntil || !perms().canControlGame) { slotWanted = false; if (spheres.isEmpty()) sphereTries = 0; return false }
        slotWanted = (0 until 5).none { ScreenState.slotEmpty(bmp, it) }
        // Купленная карточка ещё летит и займёт последний слот раньше награды.
        if (slotWanted || pendingBuy != null || pendingSell != null || pendingPlace != null || battleAct != null || now - (recentBuy?.at ?: 0L) < 450 || now - sphereTapAt < 700) return false
        if (sphereTries >= 5) { sphereTries = 0; sphereRestUntil = now + 6000; return false }
        val p = spheres.first(); val (w, h) = screen()
        sphereTapAt = now; sphereTries++
        if (GestureController.tap(p.x * w, p.y * h).also { prizeFlying = it }) log("Забираю награду из шара")
        delay(200)
        return true
    }

    private suspend fun handleOrb(bmp: Bitmap): Boolean {
        if (handleSphere(bmp)) return true
        // Жёлто-зелёная сфера с эликсиром: узнаём точно, поэтому соседние войска не мешают.
        val gold = PixelOps.findElixirOrb(bmp)
        // Вторая встреча на том же месте за полторы секунды: полоски войск закрывают сферу, и видно её не на каждом кадре.
        val goldBefore = goldSeen?.takeIf { System.currentTimeMillis() - goldSeenAt < 1500 }
        if (gold != null) { goldSeen = gold; goldSeenAt = System.currentTimeMillis() }
        if (gold != null && goldBefore != null && abs(gold.x - goldBefore.x) < 0.02f && abs(gold.y - goldBefore.y) < 0.02f && perms().canControlGame) {
            val t = System.currentTimeMillis()
            if (goldAt?.let { abs(it.x - gold.x) < 0.03f && abs(it.y - gold.y) < 0.03f } != true) goldTries = 0
            // Не собралась с четырёх нажатий — это не сфера: отдыхаем пять секунд.
            if (goldTries >= 4 && t - goldTapAt > 5000) goldTries = 0
            if (goldTries < 4 && t - goldTapAt > 450) {
                goldTapAt = t; goldAt = gold; goldTries++
                val (gw, gh) = screen()
                val ok = GestureController.tap(gold.x * gw, gold.y * gh)
                if (ok) log("Беру сферу с эликсиром")
                delay(120)
                return ok
            }
        }
        // Прочие сферы ищем по форме и только в расстановке: в бою за них принимались войска и взрывы, а нажатие на войско
        // открывает окно, которое съедает следующую покупку.
        if (!wasDeploy || spheres.isNotEmpty()) return false
        if (System.currentTimeMillis() - orbLookAt < 180) return false
        orbLookAt = System.currentTimeMillis()
        val o = PixelOps.findOrb(bmp)
        if (o == null) { lastOrb = null; orbRepeat = 0; orbSeen = null; return false }
        // Взрывы в бою вспыхивают на миг, сфера держится: нажимаем, когда увидели её дважды рядом.
        val before = orbSeen; orbSeen = o
        if (before == null || abs(before.x - o.x) > 0.06f || abs(before.y - o.y) > 0.06f) return false
        if (!perms().canControlGame) return false
        // Крупное войско по форме похоже на сферу: на занятых клетках сфер не бывает.
        occupiedCells(bmp)
        val seenAfter = System.currentTimeMillis() - 2500
        if (HexGrid.cells.indices.any { cellSeenAt[it] > seenAfter && abs(HexGrid.cells[it].x - o.x) < 0.08f && o.y - HexGrid.cells[it].y in -0.08f..0.035f }) return false
        val last = lastOrb
        if (last != null && abs(last.x - o.x) < 0.05f && abs(last.y - o.y) < 0.05f) orbRepeat++ else orbRepeat = 0
        lastOrb = o
        if (orbRepeat >= 3) return false
        val nowOrb = System.currentTimeMillis()
        while (orbTapTimes.isNotEmpty() && nowOrb - orbTapTimes.first() > 20000) orbTapTimes.removeFirst()
        if (orbTapTimes.size >= 6) {
            // Слишком много нажатий подряд — скорее всего, зацикливание: даём паузу.
            if (nowOrb - orbPauseLogAt > 20000) { orbPauseLogAt = nowOrb; log("Много нажатий на сферу подряд — пауза, чтобы не зациклиться") }
            return false
        }
        val (w, h) = screen()
        val ok = GestureController.tap(o.x * w, o.y * h)
        if (ok) { log("Нажимаю на сферу"); orbTapTimes.addLast(nowOrb) }
        delay(300)
        return ok
    }

    private var goldSeen: Point? = null
    private var goldSeenAt = 0L
    private var goldAt: Point? = null
    private var goldTapAt = 0L
    private var goldTries = 0

    private val barSeenAt = LongArray(5)
    /** В этом матче крайний правый слот меняет войско каждый раунд («Скамейка Пандоры»): прежнее название больше не верно. */
    private var glowBench = false
    private var digitsAt = 0L
    private var deploySince = 0L
    /** Слияния за матч: задание закрывается на 45, до этого крутим «круг». */
    private var mergesDone = 0
    private var roundSeen = 0
    private var roundSeenAt = 0L

    /** Длина расстановки по раундам, секунды. */
    private fun phaseSecs(round: Int) = 10f + 5f * round.coerceIn(1, 7)

    private fun value(cost: Int, stars: Int) = cost * (1 shl (2 * (stars.coerceIn(1, 4) - 1)))

    private fun isGoblin(id: String?, k: LoopKnowledge) = id != null && k.troops[id]?.let { it.trait == "goblin" || it.trait2 == "goblin" } == true
    /** Разные гоблины у нас сейчас, на поле и скамейке. */
    private fun goblinKinds(k: LoopKnowledge): Set<String> =
        (board.values.map { it.troopId } + held.mapNotNull { it?.troopId }).filter { isGoblin(it, k) }.toSet()

    /** Кого брать раньше: копейщик — всегда, другие гоблины — в первых раундах, пока их меньше двух. */
    private fun prefer(id: String?, k: LoopKnowledge): Int = when {
        id == "spear_goblin" -> 2
        roundNo <= 2 && isGoblin(id, k) && goblinKinds(k).let { id !in it && it.size < 2 } -> 1
        else -> 0
    }

    /** Гоблина в первых раундах не продаём, если без него их останется меньше двух. */
    private fun keepGoblin(id: String?, stars: Int, left: Float, k: LoopKnowledge) =
        roundNo <= 2 && isGoblin(id, k) && (stars == 1 || left < 8f) && goblinKinds(k).size <= 2

    /** Войско сборки 2★ и выше с 5-го раунда из круга не продаём: пора собирать состав. */
    private fun keepBuild(stars: Int, inBuild: Boolean) = roundNo >= 5 && stars >= 2 && inBuild

    /** Клетки и слоты с тем, что не продаётся (чучело свойства): больше их не трогаем, пока там кто-то стоит. */
    private val fixed = mutableSetOf<Int>()
    private val fixedSlots = mutableSetOf<Int>()
    /** Слоты, куда упала награда из шара. Пока её не узнали, не продаём: на записи 0.15.0 так ушла Лучница 3★ под именем только что купленного гоблина. */
    private val prizeSlots = mutableSetOf<Int>()

    private fun keepSlot(i: Int) = i in fixedSlots || (i in prizeSlots && held[i] == null)

    /** Награда ещё летит на скамейку. Купи бот сейчас карточку — и награда получит её имя, поэтому ждём до 0,7 с. */
    private var prizeFlying = false
    private fun prizeWait(now: Long): Boolean { if (now - sphereTapAt >= 700) prizeFlying = false; return prizeFlying }

    /** Новое войско на скамейке — награда, если после нажатия на шар бот ничего не покупал. */
    private fun fromSphere(buy: PendingBuy?, now: Long) = sphereTapAt > 0L && now - sphereTapAt < 2000 && (buy == null || buy.at < sphereTapAt)
    private val slotSellFails = IntArray(5)

    /** Войска, которым уже отдали предмет или метку: клетка → войско. */
    private val equipped = HashMap<Int, String>()
    private fun hasItem(ix: Int) = equipped[ix]?.let { it == board[ix]?.troopId } == true
    /** Предмет проданного войска возвращается к нам (видно на записи игрока), поэтому в первых раундах он продаже не мешает. */
    private fun keepItem(ix: Int) = roundNo >= 4 && hasItem(ix)

    /** Расстановка перед боем: кого поставить и кого снять. */
    private fun lineUp(k: LoopKnowledge, bmp: Bitmap, bench: List<BenchUnit?>, stars: IntArray, build: Build, full: Boolean): LineSwap? {
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        fun unit(ref: Int, field: Boolean, id: String?, st: Int, inBuild: Boolean): LineUnit {
            val v = value(id?.let { k.troops[it]?.cost } ?: 2, st)
            return LineUnit(ref, field, id, st, if (roundNo >= 4 && inBuild) v * 2 else v, isGoblin(id, k))
        }
        val f = occ.indices.filter { occ[it] }.map { ix ->
            val u = board[ix]
            // Не продаётся или с предметом — считаем, что снимать нельзя.
            val stay = ix in fixed || (fieldSellFails[ix] ?: 0) >= 3 || hasItem(ix)
            unit(ix, true, u?.troopId, if (stay) 4 else (fieldNow[HexGrid.cells[ix].toHex()] ?: 0).coerceAtLeast(u?.stars ?: 1), u != null && CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, build))
        }
        val b = bench.filterNotNull().filter { it.slot !in fixedSlots || !full }.map { unit(it.slot, false, it.troopId, stars[it.slot].coerceAtLeast(if (it.twoStar) 2 else 1), CycleStrategy.inBuild(it.trait, it.troopId, build)) }
        return LineUp.next(f + b, if (full) f.size else f.size + 1, if (roundNo <= 2) 2 else 0)
    }

    private class PendingItem(val cell: Int, val count: Int, val at: Long, val mark: Boolean = false, val gear: String? = null)
    private var pendingItem: PendingItem? = null
    private var itemFrames = 0
    private var itemFails = 0

    /** Топор ждёт Хлопушку: в запасе (или уже на ней) лежит обычный или легендарный. Раунд, когда бот его увидел. */
    private var axeRound = 0
    private var axeLookAt = 0L
    private var axeHere = false
    private val worn = LinkedHashMap<String, String>()
    private fun isAxe(id: String?) = id == "axe" || id == "l_axe"

    /** Что лежит на месте [i] запаса: по картинке, а незнакомое — по тому, что сами выбрали в награду или что вернулось от проданного войска. */
    private fun stockItem(bmp: Bitmap, i: Int): com.mergetacticsai.strategy.GameItem? {
        ItemBook.match(ScreenState.itemLook(bmp, i), duchess || ItemBook.DAGGER in gears)?.let { return it }
        val id = gears.firstOrNull { g -> ItemBook.items.any { it.id == g && (it.look.isEmpty() || g == ItemBook.DAGGER) } } ?: gears.firstOrNull() ?: worn.entries.lastOrNull { (g, u) -> ItemBook.items.any { it.id == g && (it.look.isEmpty() || g == ItemBook.DAGGER) } && u !in equipped.values }?.key
        return id?.let { g -> ItemBook.items.firstOrNull { it.id == g } }
    }

    private fun lookAxe(bmp: Bitmap, now: Long) {
        if (now - axeLookAt < 400) return
        axeLookAt = now
        axeHere = (0..2).takeWhile { ScreenState.itemAt(bmp, it) }.any { isAxe(stockItem(bmp, it)?.id) }
        if (axeHere && axeRound == 0) { axeRound = roundNo; log("Топор — для Хлопушки: ${if (haveStar()) "отдам ей перед боем" else "жду её до двух раундов"}") }
    }
    private fun haveStar() = board.values.any { it.troopId == STAR_ID } || held.any { it?.troopId == STAR_ID }
    /** Топор пока никому не отдаём: Хлопушки на поле нет, но она на скамейке или ещё может прийти. Ждать дольше двух раундов или с последними тремя жизнями нельзя. */
    private fun saveAxe() = board.values.none { it.troopId == STAR_ID } && (roundNo - axeRound < 2 && !(ownHp in 1..3))
    /** Кому бережём место в составе: Хлопушке, пока топор ждёт её или уже на ней. */
    private fun carrier(): Int {
        val on = equipped.values.any { it == STAR_ID } && worn.any { (g, u) -> isAxe(g) && u == STAR_ID }
        return if (on || axeHere && (haveStar() || saveAxe())) com.mergetacticsai.map.S12.index[STAR_ID] ?: -1 else -1
    }

    /**
     * Предметы и метки свойств лежат над магазином. На войско надевается один. Отдаём перед самым боем, когда состав уже не меняется,
     * тому на поле, кому предмет полезнее ([ItemBook.fit]): защитный — крепкому бойцу впереди, боевой — тому, кто бьёт сильнее.
     */
    private suspend fun handleItem(k: LoopKnowledge, bmp: Bitmap, build: Build, w: Int, h: Int, only: String? = null): Boolean {
        val now = System.currentTimeMillis()
        val count = (0..2).takeWhile { ScreenState.itemAt(bmp, it) }.size
        pendingItem?.let { p ->
            if (count < p.count) { if (p.mark) emblemOn = board[p.cell]?.troopId; p.gear?.let { g -> gears.remove(g); board[p.cell]?.let { u -> worn.remove(g); worn[g] = u.troopId }; if (isAxe(g)) axeHere = false }; board[p.cell]?.let { equipped[p.cell] = it.troopId; log("Предмет надет: «${unitName(k, it)}»") }; pendingItem = null; itemFails = 0; itemFrames = 0; check.act("надеть предмет", 0, true) }
            else if (now - p.at > 800) {
                check.act("надеть предмет", 0, false)
                itemFails++; pendingItem = null
                // Скорее всего, у этого войска предмет уже есть: дальше пробуем другое.
                if (itemFails % 2 == 0) board[p.cell]?.let { equipped[p.cell] = it.troopId }
            } else return true
        }
        itemFrames = if (count > 0) itemFrames + 1 else 0
        if (itemFrames < 3 || itemFails >= 6) return false
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        // Топор первым: остальные предметы Хлопушке достанутся, только если топора нет.
        val slots = (0 until count).sortedBy { if (isAxe(stockItem(bmp, it)?.id)) 0 else 1 }
        val slot = slots.firstOrNull { val id = stockItem(bmp, it)?.id; !(isAxe(id) && saveAxe()) && (only == null || id == only) } ?: return false
        val seen = ItemBook.match(ScreenState.itemLook(bmp, slot), duchess || ItemBook.DAGGER in gears)
        // Метку в ячейке узнаём по тому, что сами её выбрали: рисунка всех двенадцати у бота нет. Снаряжение без образца — так же.
        val mark = seen == null && gears.isEmpty() && emblem >= 0 && board.values.none { it.troopId == emblemOn }
        val item = seen ?: if (mark) ItemBook.items.first { it.role == com.mergetacticsai.strategy.ItemRole.TRAIT } else stockItem(bmp, slot)
        val free = board.filter { (ix, _) -> occ[ix] && ix !in fixed && !hasItem(ix) }.entries.toList()
        val to = (if (mark) free.getOrNull(com.mergetacticsai.strategy.Rewards.wearer(emblem, free.map { it.value.troopId }, free.map { it.value.stars }))
            else free.firstOrNull { isAxe(item?.id) && it.value.troopId == STAR_ID }
                ?: (if (duchess && item?.id == ItemBook.DAGGER) free.getOrNull(ItemBook.daggerTo(free.map { it.value.troopId to it.value.stars }, -1) { t -> CycleStrategy.inBuild(null, t, build) }) else null) ?: free.maxByOrNull { (_, u) -> ItemBook.fit(item, u.troopId, u.stars, CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, build)) }) ?: return false
        val c = HexGrid.cells[to.key]
        val x = ScreenState.itemX(slot) * w; val y = ScreenState.ITEM_Y * h
        val ok = act {
            if (itemFails == 0) GestureController.drag(x, y, c.x * w, (c.y - 0.012f) * h, 260)
            else GestureController.holdDrag(x, y, c.x * w, (c.y - 0.012f) * h, 200, 400, 150)
        }
        if (!ok) return false
        log("Надеваю «${if (mark) "метка «" + traitOf(emblem) + "»: у этого войска такого свойства нет" else item?.name ?: "предмет или метка"}» на «${unitName(k, to.value)}» (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1})")
        pendingItem = PendingItem(to.key, count, System.currentTimeMillis(), mark, if (mark) null else item?.id)
        delay(150)
        return true
    }

    /** В боте выбран правитель «Герцогиня кинжалов»: играем с её кинжалом, как на видео топ-игроков. С другим правителем всё это выключено. */
    private var duchess = false
    private var duchessSaid = false
    private var daggerRound = 0
    private var daggerTries = 0

    /**
     * Кинжал Герцогини один на всю катку. Пока он на ком-то надет, другому его не отдать; но стоит увести хозяина на скамейку — и кинжал снова в запасе
     * (так перевешивают оба игрока на видео). Поэтому: нашёлся боец лучше ([ItemBook.daggerTo]) — уводим старого хозяина, надеваем, а старого бот вернёт на поле сам.
     */
    private suspend fun daggerStep(k: LoopKnowledge, bmp: Bitmap, build: Build, occ: List<Boolean>, bench: BooleanArray, w: Int, h: Int): Boolean {
        if (pendingItem?.gear == ItemBook.DAGGER) return handleItem(k, bmp, build, w, h, ItemBook.DAGGER)
        if (daggerRound != roundNo) { daggerRound = roundNo; daggerTries = 0 }
        val stock = (0..2).takeWhile { ScreenState.itemAt(bmp, it) }
        val inStock = stock.any { ItemBook.match(ScreenState.itemLook(bmp, it), true)?.id == ItemBook.DAGGER }
        val cells = board.keys.filter { occ[it] && it !in fixed && it !in dummyCells }
        if (inStock) {
            worn.remove(ItemBook.DAGGER)
            // Валькирия уже ждёт кинжал — отдаём сразу. Остальным — перед боем, вместе с другими предметами.
            return cells.any { valkyrie(it) && !hasItem(it) } && handleItem(k, bmp, build, w, h, ItemBook.DAGGER)
        }
        val id = worn[ItemBook.DAGGER] ?: return false
        val from = cells.firstOrNull { equipped[it] == id && board[it]?.troopId == id } ?: return false
        val free = cells.filter { it == from || !hasItem(it) }
        val to = ItemBook.daggerTo(free.map { board.getValue(it).troopId to board.getValue(it).stars }, free.indexOf(from)) { t -> CycleStrategy.inBuild(null, t, build) }
        val slot = bench.indexOfFirst { !it }
        if (to < 0 || free[to] == from || slot < 0 || daggerTries >= 2 || pendingBoardMove != null || pendingRelocate != null) return false
        daggerTries++
        val c = HexGrid.cells[from]; val u = board.getValue(from)
        if (!act { GestureController.drag(c.x * w, (c.y - 0.012f) * h, ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, 260) }) return false
        log("Герцогиня: снимаю кинжал с «${unitName(k, u)}» (увожу на скамейку) — нужнее ему «${unitName(k, board.getValue(free[to]))}» ${board.getValue(free[to]).stars}★")
        equipped.remove(from); worn.remove(ItemBook.DAGGER)
        pendingBoardMove = PendingBoardMove(from, slot, System.currentTimeMillis(), u, true)
        delay(80)
        return true
    }
    private fun valkyrie(ix: Int) = board[ix]?.let { it.troopId == "valkyrie" && it.stars >= ItemBook.VALK_STARS } == true

    /** Дальность войск из базы симулятора: стрелков ставим в нижний ряд. */
    private val ranges: Map<String, Int> = com.mergetacticsai.map.S12.troops.associate { it.id to it.range }

    private fun range(id: String?) = ranges[id] ?: 1
    /**
     * Роль для расстановки. Хлопушка всегда идёт в середину последнего ряда и стоит там до боя: в 0.28.0 она ждала последней секунды на краю или уходила
     * туда, куда звал расчёт, и на записях 225831 вышла на своё место только в 15 боях из 24. Соперника путают остальные задние.
     */
    private fun role(id: String?) = when { id == "musketeer" -> Formation.SNIPER; id == STAR_ID -> Formation.STAR; cover && range(id) > 1 -> Formation.GUARD; else -> range(id) }
    private val STAR_ID = "firecracker"
    /** У соперника мушкетёр, а у нас Хлопушка: первые три выстрела он делает в самого дальнего, поэтому задние встают по бокам от неё. */
    private var cover = false
    private fun lookCover() {
        val foe = if (peekRound == roundNo && foeUnits.isNotEmpty()) foeUnits.values.map { it.id } else foeNow()?.map { it.id }.orEmpty()
        val need = "musketeer" in foe && board.values.any { it.troopId == STAR_ID }
        if (need != cover) { cover = need; aimed = null; against = null; if (need) log("У соперника мушкетёр: прикрываю Хлопушку задними с двух сторон") }
    }

    private var starTries = 0
    /** Хлопушка не на своём месте — ставим её первой, до остальных перестановок. Место занято своим — меняем их одним перетаскиванием. */
    private suspend fun starHome(k: LoopKnowledge, occ: List<Boolean>, w: Int, h: Int): Boolean {
        val home = Formation.STAR_CELL
        if (starTries >= 3 || home == badTile() || home in badCells || home in fixed || home in dummyCells || justPlaced(home)) return false
        val star = board.filter { (c, u) -> occ[c] && u.troopId == STAR_ID && c != pinned(occ) && c !in fixed }.maxByOrNull { it.value.stars * 100 + it.key }?.key ?: return false
        if (star == home || board[home]?.troopId == STAR_ID && occ[home] || SwapPlanner.planned(position().plan, STAR_ID).isNotEmpty()) return false
        starTries++
        if (!occ[home]) return relocate(star, home, "на её место: середина последнего ряда", k, w, h)
        if (home !in board) return false
        return swapCells(star, home, "Хлопушка встаёт на своё место", k, w, h)
    }

    /** Двое на поле меняются местами одним перетаскиванием. */
    private suspend fun swapCells(a: Int, b: Int, why: String, k: LoopKnowledge, w: Int, h: Int): Boolean {
        val from = HexGrid.cells[a]; val c = HexGrid.cells[b]
        if (!act { GestureController.drag(from.x * w, (from.y - 0.012f) * h, c.x * w, c.y * h, 180) }) return false
        log("Меняю местами: «${unitName(k, board.getValue(a))}» и «${unitName(k, board.getValue(b))}» — $why")
        val x = board.getValue(a); board[a] = board.getValue(b); board[b] = x
        val i = equipped.remove(a); val j = equipped.remove(b); if (i != null) equipped[b] = i; if (j != null) equipped[a] = j
        mute(a, b)
        movedTo.remove(a); movedTo += b; aimed = null; against = null
        delay(80)
        return true
    }
    /** В этом раунде запутываем соперника перестановкой в последнюю секунду. */
    private var trick = false
    private var tricks = 0

    /**
     * Последняя секунда расстановки: двое задних, кроме Хлопушки, меняются местами, а она остаётся в середине. Соперник видел старые места
     * и ответить уже не успеет. Против увиденного поля ход сначала проверяем на симуляторе: заметно хуже — не делаем.
     */
    private suspend fun shuffleBack(k: LoopKnowledge, occ: List<Boolean>, w: Int, h: Int): Boolean {
        if (!trick || tricks >= 2 || pendingRelocate != null || pendingPlace != null || relocFails >= 3) return false
        val pin = pinned(occ); val tile = badTile()
        fun mine(c: Int) = c in board && occ[c] && c != pin && c !in fixed && c !in dummyCells && c !in badCells
        val back = (15..19).filter { mine(it) && range(board.getValue(it).troopId) > 1 }
        val star = back.firstOrNull { board.getValue(it).troopId == "firecracker" }; val home = Formation.STAR_CELL
        val moves = ArrayList<Pair<Int, Int>>()
        if (star != null && star != home && home != tile && home !in badCells && (!occ[home] || home in back)) moves += star to home
        val rest = back.filter { it != star }.shuffled()
        if (rest.size >= 2) moves += rest[0] to rest[1]
        else if (rest.size == 1 && tricks == 0) (if (cover) listOf(16, 18) else (15..19).toList()).filter { !occ[it] && it != tile && it !in badCells && it != home }.randomOrNull()?.let { moves += rest[0] to it }
        val foe = foeUnits.values.takeIf { peekRound == roundNo && it.isNotEmpty() }?.let { FoeBook.team(FoeBook.known(it.toList())) }
        fun team(a: Int, b: Int) = FoeBook.team(board.filterKeys { occ[it] && it !in dummyCells }.map { (c, u) -> FightUnit(u.troopId, u.stars, if (c == a) b else if (c == b) a else c) })
        val base = foe?.let { fight.chance(team(-1, -1), it, 60) } ?: 0f
        val (a, b) = moves.firstOrNull { (a, b) -> foe == null || fight.chance(team(a, b), foe, 60) >= base - .05f } ?: run { tricks = 2; return false }
        tricks++
        if (!occ[b]) return relocate(a, b, "в последнюю секунду, чтобы запутать соперника", k, w, h)
        // Второй обмен тех же двоих вернул бы всё назад.
        if (star != a) tricks = 2
        return swapCells(a, b, "в последнюю секунду, чтобы запутать соперника", k, w, h)
    }
    /** Кого в этом раунде уже переставляли (клетки, где они теперь стоят). */
    private val movedTo = mutableSetOf<Int>()
    /** Клетки, на которые только что поставили войско: полоска появляется не сразу, и второе войско бот ставил туда же, выбивая первое. */
    private val placedAt = HashMap<Int, Long>()
    private val placedFrom = HashMap<Int, Int>()
    private val purse = com.mergetacticsai.strategy.Purse()
    /** Для какой покупки уже продали войско на лету: одна покупка — одна такая продажа. */
    private var quickSoldFor = 0L
    /** Сколько раз подряд не прошла покупка, за которой сразу ушла продажа. */
    private var comboBad = 0
    private fun justPlaced(ix: Int) = placedAt[ix]?.let { System.currentTimeMillis() - it < 1500 } == true
    /** Куда поставить войска против известного соперника: клетка → клетка. Считается один раз за раунд. */
    private var against: MutableMap<Int, Int>? = null

    /** Перед боем ставим войска по местам. Клетки, выбранные игроком на карте, не трогаем. */
    private suspend fun arrange(k: LoopKnowledge, bmp: Bitmap, w: Int, h: Int): Boolean {
        if (pendingRelocate != null || relocFails >= 3 || tricks > 0) return false
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        lookCover()
        if (starHome(k, occ, w, h)) return true
        val plan = position().plan
        fun free(to: Int) = !occ[to] && to !in badCells && to != badTile()
        val pin = pinned(occ)
        val mine = board.filter { (ix, u) -> occ[ix] && ix != pin && !check.blocked("переставить", ix) && SwapPlanner.planned(plan, u.troopId).isEmpty() }
        plannedMove(k, mine, occ)?.let { (ix, to) -> return relocate(ix, to, "против того, что соперник выставил", k, w, h) }
        if (aimed != null) return false
        val byRole = Formation.next(mine.mapValues { (_, u) -> role(u.troopId) to value(k.troops[u.troopId]?.cost ?: 2, u.stars) },
            occ.indices.filter { occ[it] && it !in mine }.toSet() + badCells + setOfNotNull(badTile()) + relocGiveUp.map { it.second }, movedTo)
        var why = "по местам: стрелки вниз, бойцы вперёд, от краёв"
        val move = byRole?.let { it.from to it.to } ?: run {
            val foe = FoeBook.team(foeNow() ?: return false)
            val todo = against ?: HashMap<Int, Int>().also { m ->
                against = m
                val cells = mine.keys.filter { mine.getValue(it).troopId in com.mergetacticsai.map.S12.index }
                val own = FoeBook.team(cells.map { FightUnit(mine.getValue(it).troopId, mine.getValue(it).stars, it) })
                fight.arrange(own, foe, if (peekRound == roundNo) 220 else 120, movable = { it < cells.size && !rooted(cells[it], mine) })?.forEachIndexed { i, c -> if (c != cells[i]) m[cells[i]] = c }
            }
            why = "против этого соперника так лучше"
            val next = todo.entries.firstOrNull { it.key in mine && free(it.value) } ?: return false
            todo.remove(next.key); next.key to next.value
        }
        return relocate(move.first, move.second, why, k, w, h)
    }

    /** Хлопушку на её месте и тех, кто её прикрывает, расчёт против соперника не двигает. [cell] — где войско стоит или встанет, [now] — где стоит сейчас. */
    private fun rooted(cell: Int, mine: Map<Int, PlacedUnit>, now: Int = cell): Boolean = cell == Formation.STAR_CELL && mine[now]?.troopId == STAR_ID || cover && (cell == 16 || cell == 18) && range(mine[now]?.troopId) > 1

    /** Куда встать каждому против соперника, чьё поле мы посмотрели: нынешняя клетка → нужная. null — поле не смотрели. */
    private var aimed: MutableMap<Int, Int>? = null
    private var aimedFor: Set<String> = emptySet()

    /**
     * Следующая перестановка против увиденного соперника. Начинаем с обычной расстановки углами и ищем в симуляторе, что против этих войск лучше.
     * Считаем сразу конечные места, чтобы не двигать одно войско дважды: времени перед боем на пять-шесть перестановок.
     */
    private fun plannedMove(k: LoopKnowledge, mine: Map<Int, PlacedUnit>, occ: List<Boolean>): Pair<Int, Int>? {
        if (peekRound != roundNo || foeUnits.isEmpty()) { aimed = null; return null }
        val who = mine.map { "${it.value.troopId}${it.value.stars}" }.sorted().toSet()
        if (aimed == null || who != aimedFor) {
            aimedFor = who
            val blocked = occ.indices.filter { occ[it] && it !in mine }.toSet() + badCells + setOfNotNull(badTile())
            val goal = Formation.settled(mine.mapValues { (_, u) -> role(u.troopId) to value(k.troops[u.troopId]?.cost ?: 2, u.stars) }, blocked)
            val cells = mine.keys.filter { mine.getValue(it).troopId in com.mergetacticsai.map.S12.index }
            val pin = pinned(occ)
            // Тот, кто на особой клетке, в расчёте участвует, но с места не сходит.
            val own = FoeBook.team(cells.map { FightUnit(mine.getValue(it).troopId, mine.getValue(it).stars, goal.getValue(it)) } + listOfNotNull(pin?.let { FightUnit(board.getValue(it).troopId, board.getValue(it).stars, it) }))
            if (pin != null) { own.tiled = cells.size; own.tile = tileKind() }
            val foe = FoeBook.team(FoeBook.known(foeUnits.values.toList()))
            val before = fight.chance(own, foe, 60)
            val taken = blocked + goal.filterKeys { it !in cells }.values
            val best = fight.arrange(own, foe, 220, movable = { it < cells.size && !rooted(goal.getValue(cells[it]), mine, cells[it]) }, moves = cells.size, free = { it !in taken })?.copyOf(cells.size)
            aimed = goal.toMutableMap().also { g -> best?.forEachIndexed { i, c -> g[cells[i]] = c } }
            if (best != null) log("Нашёл расстановку лучше против этого соперника: ${(before * 100).toInt()}% → ${(fight.chance(FoeBook.team(cells.mapIndexed { i, c -> FightUnit(mine.getValue(c).troopId, mine.getValue(c).stars, best[i]) }), foe, 60) * 100).toInt()}%")
        }
        val a = aimed!!
        // Сначала те, чьё место уже свободно: остальные освободятся следом.
        val next = a.entries.filter { (ix, to) -> ix in mine && ix != to && !occ[to] && to !in badCells && (ix to to) !in relocGiveUp }
            // Стрелок, застрявший впереди, важнее всех: на остальных может не хватить времени.
            .maxByOrNull { (ix, to) -> value(k.troops[mine.getValue(ix).troopId]?.cost ?: 2, mine.getValue(ix).stars) + (if (range(mine.getValue(ix).troopId) > 1 && ix / 5 < 2 && to / 5 >= 2) 100_000 else 0) } ?: return null
        a.remove(next.key); a[next.value] = next.value
        return next.key to next.value
    }

    private suspend fun relocate(ix: Int, to: Int, why: String, k: LoopKnowledge, w: Int, h: Int): Boolean {
        val from = HexGrid.cells[ix]; val c = HexGrid.cells[to]; val u = board[ix] ?: return false
        if (!act { GestureController.drag(from.x * w, (from.y - 0.012f) * h, c.x * w, c.y * h, 180) }) return false
        log("Переставляю «${unitName(k, u)}» (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1}) — $why")
        movedTo += to
        pendingRelocate = PendingRelocate(ix, to, System.currentTimeMillis(), u)
        delay(80)
        return true
    }

    // ---- соперник: кто он, чем играет и справимся ли

    private val foes = FoeBook()
    private val fight = FightCheck()
    /** Имена соперников этой катки (картинками) — номер в списке и есть номер соперника. */
    private val names = ArrayList<FloatArray>()
    private var foeId: Int? = null
    private var foeLookAt = 0L
    private var ownHp = 0
    private var ownHpAt = 0L
    /** Состав сильнее, чем у соперника: поле до конца раунда не разбираем. */
    private var hold = false
    private var holdAt = 0L
    private var foeDone = 0
    private var foeStart = 0L
    private var foeCount = 0
    private var foeGrewAt = 0L
    private var foeQueue = ArrayList<BarScanner.FoeBar>()
    private val foeUnits = LinkedHashMap<Int, FightUnit>()

    private fun foeNow(): List<FightUnit>? = foes.expected(foeId, roundNo)

    /** Соперник этого раунда подсвечен красным вверху экрана: запоминаем его имя и смотрим, встречались ли уже. */
    private fun lookAtRival(bmp: Bitmap, k: LoopKnowledge, now: Long) {
        if (now - ownHpAt > (if (hpVotes > 0) 250 else 700)) { ownHpAt = now; DigitReader.ownHp(bmp)?.let { trustHp(it); if (now - deploySince > 1200 && hpVotes == 0 && ownHp > 0) noteResult(ownHp) } }
        if (foeId != null || now - foeLookAt < 300) return
        foeLookAt = now
        val n = Rivals.foe(bmp)?.let { Rivals.name(bmp, it) } ?: return
        val i = names.indices.minByOrNull { Rivals.distance(names[it], n) }?.takeIf { Rivals.distance(names[it], n) < Rivals.SAME } ?: run { names += n; names.lastIndex }
        foeId = i
        val seen = foes.get(i)
        if (seen == null) log("Соперник раунда $roundNo — новый, его состав посмотрю перед боем")
        else log("Соперник раунда $roundNo уже был в раунде ${seen.round}: " + foeText(seen.units, k))
    }

    private fun foeText(u: Collection<FightUnit>, k: LoopKnowledge) = u.joinToString { "${if (it.id == UNKNOWN) "?" else if (it.id == com.mergetacticsai.vision.UnitEyes.DUMMY) "чучело" else k.troops[it.id]?.name ?: it.id} ${it.stars}★" }

    /** Наше поле для симулятора. */
    private fun ownTeam(occ: List<Boolean>) = FoeBook.team(board.filter { (ix, _) -> occ[ix] }.map { (ix, u) -> FightUnit(u.troopId, u.stars, ix) }).also { it.gift = gift }

    /**
     * Раз в три секунды прикидываем бой с этим соперником. Правитель на грани (здоровье 1–3) и мы и так побеждаем — поле больше не разбираем.
     * Пока здоровья хватает, крутим дальше: в симуляторе каток остановка заранее ухудшала итоговое место.
     */
    private fun checkHold(occ: List<Boolean>, full: Boolean, now: Long) {
        if (hold || roundNo < 2 || !full || now - holdAt < 3000) return
        val foe = foeNow() ?: return
        holdAt = now
        val own = ownTeam(occ)
        if (own.size < occ.count { it } - 1) return
        val c = fight.chance(own, FoeBook.team(foe), 40)
        com.mergetacticsai.record.ScreenRecorder.note("ОЦЕНКА против соперника $foeId: ${(c * 100).toInt()}%")
        // Новый стратег сам взвешивает каждую продажу, ему запрет не нужен.
        if (newBrain()) return
        if (c >= 0.75f && ownHp in 1..3) { hold = true; log("Здоровья $ownHp, а состав сильнее соперника (в симуляторе ${(c * 100).toInt()}% побед) — поле не разбираю, кручу только скамейкой") }
    }

    /** Продавать с поля уже нельзя: скоро бой, состав и так побеждает или правитель на грани. */
    private fun saveField(left: Float) = left < 8f || hold || (ownHp in 1..4 && left < 14f)

    /** Нажать на войско и прочитать окно с его карточкой. */
    private suspend fun inspect(x: Float, y: Float, before: UnitPopup.Info?, k: LoopKnowledge): UnitPopup.Info? {
        val (w, h) = screen()
        if (!GestureController.tap(x * w, y * h)) return null
        var t0 = System.currentTimeMillis(); var closed = before == null; var last: UnitPopup.Info? = null; var goneAt = 0L; var again = before == null
        while (System.currentTimeMillis() - t0 < 520) {
            delay(45)
            val b = frame() ?: continue
            val i = try { noteFrame(b); UnitPopup.read(b, k.matcher) } finally { b.recycle() }
            if (i == null) {
                closed = true
                // Первое касание только закрыло прошлое окно — из-за этого бот видел лишь каждое второе войско соперника. Нажимаем ещё раз.
                if (goneAt == 0L) goneAt = System.currentTimeMillis()
                else if (!again && System.currentTimeMillis() - goneAt >= 90) { again = true; if (!GestureController.tap(x * w, y * h)) return null; t0 = System.currentTimeMillis() }
                continue
            }
            goneAt = 0L
            // Старое окно ещё не сменилось. Одинаковые войска подряд тоже бывают: тогда ждём до 0,35 с.
            if (!closed && i == before && System.currentTimeMillis() - t0 < 350) continue
            // Окно выезжает: верим второму одинаковому чтению.
            if (i.id != null && i == last) return i
            last = i
        }
        return last
    }

    /** Первое касание при открытом окне только закрывает его. Нажимаем туда, где ничего нет, иначе пропадёт покупка. */
    private suspend fun closePopup() {
        val (w, h) = screen()
        GestureController.tap(0.30f * w, 0.355f * h); delay(60)
    }

    private var popupSince = 0L
    private var popupTapAt = 0L

    /** Окно войска осталось открытым: оно съедает первое же касание, и покупка пропадает. Секунду терпим (вдруг смотрит игрок) и закрываем. */
    private suspend fun straightenPopup(bmp: Bitmap, now: Long): Boolean {
        if (!UnitPopup.isOpen(bmp)) { popupSince = 0L; return false }
        if (popupSince == 0L) popupSince = now
        if (now - popupSince < 1000 || now - popupTapAt < 800 || !perms().canControlGame) return false
        popupTapAt = now; closePopup()
        return true
    }

    // ---- просмотр поля соперника: нажать на его портрет, прочитать состав, вернуться кнопкой «Назад»

    /** Бот сам открыл чужое поле. */
    private var peeking = false
    private var peekRound = 0
    private var peekAt = 0L
    private var peekFails = 0

    /** Кадры просмотра тоже идут в запись катки: без них его не проверить. */
    private fun noteFrame(b: Bitmap) { runCatching { com.mergetacticsai.record.ScreenRecorder.onFrame(b) } }

    private suspend fun waitFrame(ms: Long, ok: (Bitmap) -> Boolean): Boolean {
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < ms) { delay(45); val b = frame() ?: continue; if (try { noteFrame(b); ok(b) } finally { b.recycle() }) return true }
        return false
    }

    /** Нажимаем «Назад», пока не увидим своё поле. */
    private suspend fun leavePeek() {
        val (w, h) = screen()
        // Расстановка могла закончиться, и игра сама вернула наше поле: тогда на месте кнопки уже магазин.
        if (!waitFrame(150) { ScreenState.backButton(it) }) { peeking = false; shopSeen = null; return }
        repeat(4) {
            GestureController.tap(ScreenState.BACK_X * w, ScreenState.BACK_Y * h)
            if (waitFrame(500) { !ScreenState.backButton(it) }) { peeking = false; shopSeen = null; return }
        }
    }

    /**
     * Соперник раунда подсвечен красным. Нажимаем на его портрет: в расстановке видно всё его поле, войска стоят на клетках.
     * Клетки и звёзды читаем по полоскам сразу. Имена берём из прошлых встреч, а если есть [limit] миллисекунд — из окон войск.
     * Быстрый просмотр занимает около секунды: каждая лишняя секунда раунда в симуляторе стоит 0,03 места.
     */
    private suspend fun peek(bmp: Bitmap, k: LoopKnowledge, limit: Long): Boolean {
        val col = Rivals.foe(bmp) ?: return false
        val who = foeId ?: return false
        val (w, h) = screen(); val t0 = System.currentTimeMillis()
        peekRound = roundNo; peekAt = t0
        if (!GestureController.tap((col + 0.5f) / 4f * w, Rivals.PORTRAIT_Y * h)) return false
        peeking = true; log("Смотрю поле соперника")
        if (!waitFrame(1000) { ScreenState.backButton(it) }) { peeking = false; peekFails++; log("Поле соперника не открылось (попытка $peekFails из 3)"); return true }
        peekFails = 0
        // Ждём, пока число полосок перестанет расти.
        foeVotes.clear()
        var bars = emptyList<BarScanner.FoeBar>(); var stars = emptyList<Int>(); var same = 0
        waitFrame(900) { b ->
            val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            val on = BarScanner.foes(px, b.width, b.height).filter { it.cell != null }.distinctBy { it.cell }
            lookAtFoes(b, on, k)
            same = if (on.isNotEmpty() && on.size == bars.size) same + 1 else 0
            bars = on; stars = on.map { ScreenState.foeStars(b, it) }
            // Кого-то ещё не узнали — смотрим чуть дольше: по неполному составу бот обещал 100 % и проигрывал.
            same >= 2 && (same >= 9 || on.all { foeName(foeAt(it)) != null })
        }
        val old = FoeBook.match(foes.get(who)?.units.orEmpty(), bars.indices.mapNotNull { i -> bars[i].cell?.let { c -> FightUnit(foeName(foeAt(bars[i])) ?: UNKNOWN, stars[i].coerceAtLeast(1), 19 - (c.row * HexGrid.COLS + c.col)) } }).associateBy { it.cell }
        val seen = LinkedHashMap<Int, FightUnit>(); var last: UnitPopup.Info? = null; var miss = 0; var named = 0
        // Окно закрывает правый верхний угол: войска оттуда смотрим последними, закрыв окно.
        for (i in bars.indices.sortedBy { if (bars[it].cx > 440f && bars[it].cy < 960f) 1 else 0 }) {
            val t = bars[i]; val c = t.cell ?: continue; val at = 19 - (c.row * HexGrid.COLS + c.col)
            var info: UnitPopup.Info? = null
            if (foeName(at) != null) named++
            else if (miss < 2 && System.currentTimeMillis() - t0 < limit) {
                if (last != null && t.cx > 440f && t.cy < 960f) { closePopup(); last = null }
                info = inspect(t.cx / HexMap.REF_W, (t.cy + 95f) / HexMap.REF_H, last, k)
                if (info?.own == true) { last = info; break }
                if (info == null) { miss++; last = null } else { miss = 0; last = info; if (info.id != null) named++ }
            }
            val star = stars[i].takeIf { it > 0 } ?: info?.stars ?: 1
            seen[at] = FightUnit(foeName(at) ?: info?.id ?: old[at]?.id ?: UNKNOWN, star, at)
        }
        if (last != null) closePopup()
        leavePeek()
        if (seen.isEmpty()) { log("Поле соперника пустое"); return true }
        foes.put(who, roundNo, seen.values.toList()); foeUnits.clear(); foeUnits.putAll(seen)
        log("Посмотрел поле соперника за ${(System.currentTimeMillis() - t0) / 100 / 10f} с, войск ${seen.size}, узнал $named: " + foeText(seen.values, k))
        return true
    }

    /**
     * Соперник выставил войска. Две-три секунды «Готовься сражаться!» магазина нет, а войска стоят на местах — нажимаем на каждое
     * и записываем состав: он пригодится при следующей встрече.
     */
    private suspend fun foeStep(bmp: Bitmap, now: Long): Boolean {
        if (roundNo == 0 || foeDone == roundNo || !perms().canControlGame) return false
        if (foeStart == 0L && now - lastDeployAt > 9000) { foeDone = roundNo; foeUnits.clear(); noteFight(bmp); return false }
        val px = IntArray(bmp.width * bmp.height); bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        val bars = BarScanner.foes(px, bmp.width, bmp.height)
        if (foeStart == 0L) {
            val on = bars.filter { it.cell != null }.distinctBy { it.cell }
            if (ScreenState.phase(bmp) == ScreenState.Phase.READY) {
                // Соперник до последней секунды меняет состав: имена из просмотра поля забываем и узнаём заново.
                if (foeReady != roundNo) { foeReady = roundNo; foeVotes.clear() }
                lookAtFoes(bmp, on, knowledge())
            }
            // Состав уже посмотрели в расстановке: нажимать на войска второй раз незачем, сверяем только звёзды.
            if (peekRound == roundNo && foeUnits.isNotEmpty() && foeUnits.values.none { it.id == UNKNOWN } && on.all { f -> foeUnits[foeAt(f)]?.let { u -> foeName(foeAt(f)).let { it == null || it == u.id } } == true }) {
                if (on.size > foeCount) { foeCount = on.size; foeGrewAt = now }
                if (ScreenState.phase(bmp) == ScreenState.Phase.READY && (foeCount < foeUnits.size || now - foeGrewAt < 250)) return true
                for (f in on) { val at = f.cell!!.let { 19 - (it.row * HexGrid.COLS + it.col) }; val st = ScreenState.foeStars(bmp, f); foeUnits[at]?.let { if (st > 0) foeUnits[at] = it.copy(stars = st) } }
                foeDone = roundNo; foeId?.let { foes.put(it, roundNo, foeUnits.values.toList()) }; noteFight(bmp)
                return true
            }
            // Войска появляются по одному: ждём, пока их число не перестанет расти.
            // Соперник выходит в последнюю секунду перед боем, по одному войску. Начинаем, когда вышли все или число перестало расти.
            if (on.size > foeCount) { foeCount = on.size; foeGrewAt = now }
            if (foeCount == 0) return false
            val calm = now - foeGrewAt
            // У соперника с Эликсирным драконом на одно войско больше обычного: после последнего ждём дольше, чем раньше (было 250 мс).
            if (calm < 450 || (foeCount < FoeBook.cap(roundNo) && calm < 900)) return true
            if (on.isEmpty()) { foeDone = roundNo; return false }
            foeStart = now
            val old = foeUnits.values.toList().ifEmpty { foes.get(foeId)?.units.orEmpty() }; foeUnits.clear()
            for (f in on) { val at = foeAt(f); foeUnits[at] = FightUnit(foeName(at) ?: UNKNOWN, ScreenState.foeStars(bmp, f).coerceAtLeast(1), at) }
            FoeBook.match(old, foeUnits.values.toList()).forEach { foeUnits[it.cell] = it }
            foeVotes.clear()
            // Окно закрывает правый верхний угол: одно войско оттуда смотрим первым, остальные — в конце, закрыв окно.
            fun hidden(b: BarScanner.FoeBar) = b.cx > 440f && b.cy < 960f
            // Нажимаем только на тех, кого не узнали по фигурке.
            val (under, open) = on.filter { foeUnits[foeAt(it)]?.id == UNKNOWN }.partition { hidden(it) }
            foeQueue = ArrayList(under.take(1) + open + under.drop(1))
        }
        val k = knowledge(); var last: UnitPopup.Info? = null; val left = foeQueue.size
        while (foeQueue.isNotEmpty() && System.currentTimeMillis() - foeStart < 3600) {
            val t = foeQueue.removeAt(0); val cell = t.cell ?: continue
            if (last != null && t.cx > 440f && t.cy < 960f) { closePopup(); last = null }
            // Бой мог уже начаться — ищем полоску рядом с прежним местом.
            val b = frame() ?: break
            val here = try { b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); BarScanner.foes(px, b.width, b.height) } finally { b.recycle() }
            val at = here.minByOrNull { abs(it.cx - t.cx) + abs(it.cy - t.cy) }?.takeIf { abs(it.cx - t.cx) + abs(it.cy - t.cy) < 130f } ?: if (last != null) t else continue
            val i = inspect(at.cx / HexMap.REF_W, (at.cy + 95f) / HexMap.REF_H, last, k) ?: continue
            last = i
            val at0 = 19 - (cell.row * HexGrid.COLS + cell.col)
            if (!i.own) foeUnits[at0] = FightUnit(i.id ?: foeUnits[at0]?.id ?: UNKNOWN, i.stars, at0)
        }
        if (last != null) closePopup()
        foeDone = roundNo
        // Нового кадра может не быть — тогда записываем бой по старому: на записи 0.22.0 так пропал третий раунд.
        frame().let { f -> try { noteFight(f ?: bmp) } finally { f?.recycle() } }
        if (foeUnits.isNotEmpty()) {
            foeId?.let { foes.put(it, roundNo, foeUnits.values.toList()) }
            log("Состав соперника (узнал ${foeUnits.values.count { it.id != UNKNOWN }} из ${foeUnits.size}): " + foeText(foeUnits.values, k))
        }
        return true
    }

    private class Vote(val id: String, var n: Int, var at: Long, val from: Long = at)
    /** Кого глаза видят на месте (клетка или 100 + слот) и сколько кадров подряд. */
    private val votes = HashMap<Int, Vote>()

    /** Двоих только что поменяли местами: на экране ещё прежние места, и до этого времени имена там не поправляем. В эмуляторе бот так вернул обоих обратно. */
    private val muted = HashMap<Int, Long>()
    private fun mute(a: Int, b: Int) { val t = System.currentTimeMillis() + SWAP_MS + 300; for (r in intArrayOf(a, b)) { muted[r] = t; votes.remove(r); agreed.remove(r) } }
    private fun sees(r: Int) = votes[r]?.let { it.n >= 3 && System.currentTimeMillis() - it.at < 1200 } == true

    /**
     * Узнаём каждое своё войско по фигурке. Раньше бот помнил, что куда купил, и сбивался: на записи 0.14.0 под чужим именем стояло каждое
     * четвёртое войско. Имени верим со второго кадра подряд.
     */
    private fun lookAround(bmp: Bitmap, bench: BooleanArray, k: LoopKnowledge, now: Long) {
        val eyes = k.eyes ?: return
        votes.entries.removeAll { (r, v) -> if (r >= 100) !bench[r - 100] else now - v.at > 1500 }
        fun vote(r: Int, cx: Float, cy: Float): String? {
            // Обмен ещё летит: на экране прежние места, по ним имена не поправляем.
            pendingSwap?.let { if ((r == it.cell || r == 100 + it.slot) && now - it.at < SWAP_MS) return null }
            muted[r]?.let { if (now < it) return null }
            var s = eyes.look(bmp, cx, cy)
            // Гигантского скелета сеть своих войск не знает и молчит, а под ним остаётся имя того, кто стоял тут раньше: на записи 0.24.0 он два раунда числился
            // Мегарыцарем. Сеть войск соперника его знает; на семи записях ложных срабатываний нет.
            if (s.sure < com.mergetacticsai.vision.UnitEyes.SURE) k.foeEyes?.look(bmp, cx, cy)?.let { if (it.id == "giant_skeleton" && it.sure > .3f) s = com.mergetacticsai.vision.UnitEyes.Seen(it.id, 1f) }
            // Без цифры уровня это чучело, на кого бы оно ни было похоже.
            val plain = !com.mergetacticsai.vision.BarScanner.level(bmp.width, bmp.height, cx, cy) { x, y -> bmp.getPixel(x, y) }
            val id = if (plain) com.mergetacticsai.vision.UnitEyes.DUMMY else s.id ?: return null
            if (!plain && s.sure < com.mergetacticsai.vision.UnitEyes.SURE) return null
            val v = votes[r]
            if (v != null && v.id == id) { v.n++; v.at = now } else votes[r] = Vote(id, 1, now)
            // Имя, которое глаза уже подтвердили, — почти наверняка верное.
            if (votes.getValue(r).n >= 3 && nameOf(r) == id) agreed[r] = id
            return id.takeIf { votes.getValue(r).n >= 2 }
        }
        // Имя, которое бот уже знает, меняем с третьего кадра: войско в прыжке или под вспышкой на миг похоже на другое.
        // Подтверждённое — только с девятого и не раньше чем через секунду: Босс-бандитка в замахе похожа на Лучницу, и бот на записи 0.17.0 продал её 2★ как Лучницу.
        // Войско 3★ и выше дороже ошибки: чужое имя ему даём только через четыре секунды — в эмуляторе П.Е.К.К.А. 4★ за спиной соседа стала «Валькирией» и была продана.
        fun firm(r: Int) = votes[r]?.let { if (nameOf(r) != null && (if (r >= 100) benchMem[r - 100] else board[r]?.stars ?: 0) >= 3) it.n >= 30 && now - it.from > 4000 else if (agreed[r] == nameOf(r) && agreed[r] != null) it.n >= 9 && now - it.from > 1000 else it.n >= 3 } == true
        val fixes = ArrayList<String>()
        fun name(id: String?) = id?.let { k.troops[it]?.name ?: it } ?: "?"
        for (b in com.mergetacticsai.vision.BitmapBars.field(bmp)) {
            val ix = b.cell.toGrid()?.let { HexGrid.indexOf(it) } ?: continue
            if (building in 1..99 && ix == building) { fixed += ix; dummyCells += ix; board.remove(ix); continue }
            val id = vote(ix, b.cx, b.cy) ?: continue
            if (id == com.mergetacticsai.vision.UnitEyes.DUMMY) { if (board[ix] != null && votes.getValue(ix).let { it.n < 4 || now - it.from < 500 }) continue; fixed += ix; dummyCells += ix; board.remove(ix); continue }
            fixed -= ix; dummyCells -= ix; val u = board[ix]
            if (u?.troopId == id || (u != null && (!firm(ix) || u.troopId in k.troops && !eyes.knows(u.troopId)))) continue
            if (u != null) fixes += "${HexMap.label(b.cell)} ${name(u.troopId)} → ${name(id)}"
            board[ix] = PlacedUnit(id, (fieldNow[b.cell] ?: 0).takeIf { it > 0 } ?: u?.stars ?: 1); equipped.remove(ix); missingSince.remove(ix)
        }
        for ((i, c) in ScreenState.benchBoxes(bmp)) if (bench[i]) {
            if (building in 1..99 && i in prizeSlots && building !in dummyCells && now - dummyAt > 1200) building = 100 + i
            if (building == 100 + i) { fixedSlots += i; dummyBench += i; held[i] = null; continue }
            val id = vote(100 + i, c.first, c.second) ?: continue
            if (id == com.mergetacticsai.vision.UnitEyes.DUMMY) { if (held[i]?.troopId != null && votes.getValue(100 + i).let { it.n < 4 || now - it.from < 500 }) continue; fixedSlots += i; dummyBench += i; held[i] = null; continue }
            fixedSlots -= i; dummyBench -= i; val u = held[i]
            if (u?.troopId == id || (u?.troopId != null && (!firm(100 + i) || !eyes.knows(u.troopId)))) continue
            if (u != null) fixes += "слот ${i + 1} ${name(u.troopId)} → ${name(id)}"
            // Войска поменяли местами рукой: раз на скамейке теперь тот, кто числился на поле, то на поле — тот, кто был здесь.
            // На записи 0.25.0 бот этого не понял, насчитал двух Лучниц и продал Гоблинов.
            val was = u?.troopId
            if (was != null) board.keys.firstOrNull { board[it]?.troopId == id && votes[it]?.id == was }?.let { c ->
                board[c] = PlacedUnit(was, (fieldNow[HexGrid.cells[c].toHex()] ?: 0).takeIf { it > 0 } ?: 1); agreed.remove(c); fixes += "${HexMap.label(HexGrid.cells[c].toHex())} ${name(id)} → ${name(was)}"
            }
            val t = k.troops[id]
            held[i] = Held(null, t?.cost, t?.trait?.takeIf { it.isNotEmpty() }, id, u?.boughtAt ?: now)
        }
        // Два одинаковых войска с одной звездой при расстановке сразу сливаются. Видим пару — значит, одно имя устарело: верим свежему взгляду.
        twins.clear()
        if (ScreenState.shopReady(bmp)) {
            val all = (0 until 5).filter { bench[it] && held[it]?.troopId != null }.map { Triple(100 + it, held[it]!!.troopId!!, benchMem[it]) } + board.filter { (ix, u) -> ix !in fixed && !FieldFixer.isPseudo(u.troopId) }.map { (ix, u) -> Triple(ix, u.troopId, u.stars) }
            for (g in all.groupBy { it.second to it.third }.values) if (g.size > 1 && g[0].third < 4) for ((r, id, _) in g) {
                agreed.remove(r); val v = votes[r]
                if (v != null && v.id != id && v.id != com.mergetacticsai.vision.UnitEyes.DUMMY && now - v.at < 400) {
                    if (r >= 100) { val t = k.troops[v.id]; held[r - 100] = Held(null, t?.cost, t?.trait?.takeIf { it.isNotEmpty() }, v.id, held[r - 100]?.boughtAt ?: now) } else board[r] = board.getValue(r).copy(troopId = v.id)
                    fixes += "${if (r >= 100) "слот ${r - 99}" else HexMap.label(HexGrid.cells[r].toHex())} ${name(id)} → ${name(v.id)} (двойник)"
                } else twins += r
            }
        }
        if (twins.isEmpty()) twinAt = 0L else if (twinAt == 0L) twinAt = now
        if (fixes.isNotEmpty()) com.mergetacticsai.record.ScreenRecorder.note("ГЛАЗА поправили: " + fixes.joinToString(", "))
    }

    /** Имена войск соперника по клеткам его половины: клетка → имя → сколько кадров. */
    private val agreed = HashMap<Int, String>()
    /** Войска-двойники, которых не может быть, и с какого времени их видим. */
    private val twins = HashSet<Int>()
    private var twinAt = 0L
    private fun nameOf(r: Int) = if (r >= 100) held[r - 100]?.troopId else board[r]?.troopId
    /** Глаза сейчас видят в этом войске кого-то другого: продавать рано. */
    private fun unsure(r: Int): Boolean { if (r in twins && System.currentTimeMillis() - twinAt < 1500) return true; val v = votes[r] ?: return false; return v.id != nameOf(r) && System.currentTimeMillis() - v.at < 700 }
    private val foeVotes = HashMap<Int, HashMap<String, Int>>()
    private var foeReady = 0

    private fun foeAt(f: BarScanner.FoeBar) = f.cell!!.let { 19 - (it.row * HexGrid.COLS + it.col) }

    private fun lookAtFoes(bmp: Bitmap, on: List<BarScanner.FoeBar>, k: LoopKnowledge) {
        val eyes = k.foeEyes ?: k.eyes ?: return
        for (f in on) {
            val s = eyes.look(bmp, f.cx, f.cy)
            val id = if (s.sure < 0.97f && eyes.crimson(bmp, f.cx, f.cy) > com.mergetacticsai.vision.UnitEyes.CRIMSON) "boss_bandit" else if (s.sure >= com.mergetacticsai.vision.UnitEyes.SURE) s.id ?: continue else continue
            foeVotes.getOrPut(foeAt(f)) { HashMap() }.merge(id, 1, Int::plus)
        }
    }

    private fun foeName(at: Int) = foeVotes[at]?.maxByOrNull { it.value }?.key

    /** Незнакомое своё войско: с какого времени видим и сколько раз смотрели. Ключ — клетка, у скамейки 100 + слот. */
    private val strangeSince = HashMap<Int, Long>()
    private val strangeTries = HashMap<Int, Int>()

    /** Нажимаем на своё незнакомое войско и узнаём, кто это. Без кнопки «Продать» — чучело: продавать его больше не пробуем. */
    private suspend fun knowOwn(bmp: Bitmap, bench: BooleanArray, k: LoopKnowledge, left: Float, now: Long): Boolean {
        // Стартовое войско узнаём до первой покупки: тогда видно и его пары в магазине.
        val first = roundNo == 1 && ownedSigs.isEmpty()
        // С глазами окна нужны только для тех, кого глаза полторы секунды не узнают.
        val slow = if (k.eyes != null) 900 else 0
        if (left < 4f || now - deploySince < (if (first) 300 else 900) + slow / 2) return false
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        val odd = (if (guess == null) occ.indices.filter { occ[it] && it !in board && it !in fixed } else emptyList()) + (0 until 5).filter { bench[it] && held[it] == null && it !in fixedSlots }.map { 100 + it }
        strangeSince.keys.retainAll(odd.toSet())
        val key = odd.firstOrNull { now - strangeSince.getOrPut(it) { now } > (if (first) 120 else 700) + slow && (strangeTries[it] ?: 0) < 2 } ?: return false
        return look(key, k)
    }

    /** Нажать на своё войско [key] (клетка или 100 + слот) и записать, кто это. */
    private suspend fun look(key: Int, k: LoopKnowledge): Boolean {
        strangeTries[key] = (strangeTries[key] ?: 0) + 1
        val x = if (key >= 100) ScreenRegions.benchX[key - 100] else HexGrid.cells[key].x
        val y = if (key >= 100) ScreenRegions.BENCH_Y - 0.012f else HexGrid.cells[key].y - 0.018f
        val i = inspect(x, y, null, k)
        if (i != null) closePopup()
        if (i == null || !i.own) return true
        val t = i.id?.let { k.troops[it] }
        if (key >= 100) {
            if (!i.sellable) fixedSlots += key - 100
            else if (t != null) held[key - 100] = Held(null, t.cost, t.trait.takeIf { it.isNotEmpty() }, t.id)
        } else {
            if (!i.sellable) fixed += key
            else if (i.id != null) board[key] = PlacedUnit(i.id, i.stars)
        }
        log(if (i.sellable) "Узнал своё войско: ${t?.name ?: "не из каталога"} ${i.stars}★" else "Это чучело: кнопки «Продать» нет, не трогаю")
        return true
    }

    // ---- после катки

    private var endAt = 0L
    private var endSeen = ScreenState.End.NONE
    private var endTries = 0
    private var endTapAt = 0L
    /** Место в катке с экрана итогов, 0 — ещё не видели. */
    private var place = 0
    private var placeTry = 0
    private var placeTryAt = 0L
    /** Место засчитываем, только когда треть секунды подряд видим одну и ту же цифру: экран проявляется постепенно. */
    private fun readPlace(bmp: Bitmap, now: Long) {
        val p = ScreenState.place(bmp)
        if (p != placeTry) { placeTry = p; placeTryAt = now }
        else if (p > 0 && now - placeTryAt >= 330) { place = p; com.mergetacticsai.record.ScreenRecorder.note("МЕСТО $p") }
    }
    private var leftAt = 0L

    /** Экраны после катки: «Выйти», затем «Играть ещё». */
    private suspend fun handleEnd(bmp: Bitmap, now: Long): Boolean {
        // Только сразу после катки: похожие кнопки бывают и в других местах игры.
        if (!playOn() || !perms().canControlGame || arenaAt == 0L || now - arenaAt > 180_000) return false
        val e = ScreenState.endScreen(bmp)
        if (e == ScreenState.End.NONE) {
            endSeen = e
            if (leftAt != 0L && now - leftAt > 30_000) { leftAt = 0L; log("Кнопки «Играть ещё» не вижу. Начни катку сам — дальше бот подхватит") }
            return false
        }
        if (e != endSeen) { endSeen = e; endAt = now; return true }
        // Кнопки выезжают с анимацией.
        if (now - endAt < 900 || now - endTapAt < 2500) return true
        if (endTries >= 6) return true
        // Цифра места видна только на первой странице: дочитываем её, прежде чем нажимать.
        if (endTries == 0 && place == 0 && now - endAt < 2500) return true
        endTapAt = now; endTries++; leftAt = now
        val (w, h) = screen()
        val again = e == ScreenState.End.AGAIN
        // Экран итогов: последний бой закончился. Выиграл его только занявший первое место; когда осталось двое, экрана «Выйти» нет и у проигравшего.
        if (endTries == 1) { if (place > 0) noteResult(if (place == 1) ownHp else 0) else if (!again) noteResult(0); if (place > 0) log("Место в катке: $place"); if (roundNo != 0) { log("Матч закончился"); forgetMatch() } }
        if (again) runCatching { com.mergetacticsai.record.ScreenRecorder.nextMatch() }
        if (GestureController.tap((if (again) ScreenState.END_LEFT_X else ScreenState.END_RIGHT_X) * w, ScreenState.END_Y * h)) log(if (again) "Катка окончена — нажимаю «Играть ещё»" else "Катка окончена — нажимаю «Выйти»")
        delay(300)
        return true
    }

    private var roomSince = 0L
    private var softFails = 0

    /**
     * Пока вылетают новые карточки, покупать всё равно нельзя — за это время ставим войско со скамейки на свободное место.
     * В симуляторе каток это ничего не стоит (разница мест −0,007 ± 0,014), зато поле полное с первых раундов, что бы ни случилось с часами.
     */
    private suspend fun quickPut(bmp: Bitmap, bench: BooleanArray, k: LoopKnowledge, build: Build, now: Long, w: Int, h: Int): Boolean {
        if (!newBrain() || softFails >= 3 || !ScreenState.hasRoom(bmp)) { roomSince = 0L; return false }
        if (roomSince == 0L) roomSince = now
        // Купленное войско само встаёт на поле: ждём, пока оно займёт место.
        if (now - roomSince < 120 || now - (recentBuy?.at ?: 0L) < 200 || pendingPlace != null || !placeGate.canTry() || bench.none { it }) return false
        val left = ScreenState.timeLeft(bmp) * phaseSecs(roundNo)
        if (left < 1f) return false
        val occ = occupiedCells(bmp); syncBoard(occ)
        val st = ScreenState.benchStars(bmp)
        fillHand(occ, bench, { if (st[it] > 0) st[it] else benchMem[it].coerceAtLeast(1) }, listOf(null, null, null), lastElixir, false, left - 1.2f, false, build, k)
        val i = brain.put(hand); if (i < 0) return false
        val slot = handRef[i] - 100
        if (held[slot] == null) return false
        return putUnit(slot, hand.id[i], hand.star[i], occ, w, h, soft = true)
    }

    private suspend fun quickSell(k: LoopKnowledge, build: Build, bmp: Bitmap, bench: BooleanArray, now: Long, w: Int, h: Int) {
        val left = ScreenState.timeLeft(bmp) * phaseSecs(roundNo)
        if ((if (newBrain()) left - 1.8f < brain.p.tail + 3f else roundNo !in 2..5 || mergesDone >= SpinPlanner.MERGE_GOAL || left < 8.5f) || sellFails > 0 || now - (recentBuy?.at ?: 0L) > 700) return
        if (newBrain()) {
            if (quickSoldFor == lastBuyTapAt) return
            val e = purse.see(DigitReader.elixir(bmp) ?: return, now)
            // Пусто — продаём готовое 2★. Полно, а скамейка занята — освобождаем слот, пока вылетают карточки: купить сейчас всё равно нельзя.
            if (e in 3..5) return
            val st = ScreenState.benchStars(bmp)
            if ((0 until 5).any { bench[it] && st[it] == 0 }) return
            val occ = occupiedCells(bmp)
            syncBoard(occ)
            fillHand(occ, bench, { st[it] }, listOf(null, null, null), e, !ScreenState.hasRoom(bmp), left - 1.2f, false, build, k)
            val i = if (e <= 2) brain.cash(hand) else brain.ahead(hand); if (i < 0) return
            val r = handRef[i]; if (r < 0 || unsure(r)) return
            val why = if (e <= 2) "эликсир на прокрутку" else "место под следующую карточку"
            if (if (r >= 100) held[r - 100] == null else r !in board) return
            quickSoldFor = lastBuyTapAt; purse.sold(e, Hand.refund(hand.id[i], hand.star[i]), now)
            if (r >= 100) sellBench(r - 100, why, k, w, h, rich = e >= RICH) else sellFromField(r, board[r]?.let { unitName(k, it) } ?: "незнакомое войско", why, w, h)
            return
        }
        val save = saveField(left)
        val e = DigitReader.elixir(bmp) ?: return
        if (e > 1) return
        val stars = ScreenState.benchStars(bmp)
        val b = (0 until 5).map { i -> if (!bench[i] || stars[i] == 0) null else SpinUnit(i, held[i]?.troopId, held[i]?.cost ?: 3, stars[i], CycleStrategy.inBuild(held[i]?.trait, held[i]?.troopId, build), keep = keepSlot(i) || keepGoblin(held[i]?.troopId, stars[i], left, k) || keepBuild(stars[i], CycleStrategy.inBuild(held[i]?.trait, held[i]?.troopId, build))) }
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        val f = board.filter { (ix, u) -> occ[ix] && u.stars == 2 && fieldNow[HexGrid.cells[ix].toHex()] == 2 && (fieldSellFails[ix] ?: 0) == 0 && ix !in fixed && !save }.map { (ix, u) ->
            SpinUnit(ix, u.troopId, k.troops[u.troopId]?.cost ?: 3, 2, CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, build), keep = keepItem(ix) || keepGoblin(u.troopId, 2, left, k) || keepBuild(2, CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, build)))
        }
        when (val m = SpinPlanner.quickCash(b, f)) {
            is SpinAction.Sell -> if (act { GestureController.drag(ScreenRegions.benchX[m.slot] * w, ScreenRegions.BENCH_Y * h, ScreenRegions.SELL_X * w, ScreenRegions.SELL_Y * h, FAST_DRAG) }) {
                log("Продаю «${held[m.slot]?.troopId?.let { k.troops[it]?.name } ?: "войско"}» (слот ${m.slot + 1}): ${m.reason}")
                pendingSell = PendingSell(m.slot, System.currentTimeMillis(), held[m.slot])
                delay(Timing.sellDelayMs)
            }
            is SpinAction.SellField -> sellFromField(m.cell, board[m.cell]?.let { unitName(k, it) } ?: "незнакомое войско", m.reason, w, h)
            else -> {}
        }
    }

    /** Ход во время боя: поле занято сражением, но магазин и скамейка работают. */
    private class BattleAct(val buy: PendingBuy?, val slot: Int, val at: Long)
    private var battleAct: BattleAct? = null
    private var battleFails = 0
    private var battleBad: Long? = null
    private var battleBadIds: Pair<List<String>, Int>? = null
    /** Сколько слотов было занято в момент покупки: выросло — карточка уже села. */
    private var battleCount = 0
    /** Эликсир перед покупкой: не убавился — карточка не купилась. */
    private var battleElixir = 0
    /**
     * Занятые слоты в бою, когда полосок над скамейкой нет. До 0.29.0 подсвеченный крайний слот всегда считался пустым: на «Зеркальной скамейке» и «Скамейке Пандоры»
     * бот с полной скамейкой до конца боя нажимал на карточки, которые некуда купить (запись 0.28.0, 225404, раунд 3: 20 нажатий подряд).
     */
    private fun benchFight(bmp: Bitmap, now: Long) = BooleanArray(5) {
        if (it < 4 || !glowBench) !ScreenState.slotEmpty(bmp, it)
        // Вспышка на миг прячет войско: верим, что слот пуст, через треть секунды.
        else { if (!ScreenState.slotEmpty(bmp, 4)) edgeSeenAt = now; now - edgeSeenAt < 330 }
    }
    private var edgeSeenAt = 0L
    private fun wood0(bmp: Bitmap) = (0 until 5).count { !ScreenState.slotEmpty(bmp, it) }
    private var battleShop: LongArray? = null
    /** Сколько покупок подряд в этом бою не прошло. */
    private var battleMiss = 0
    private var battleWood = BooleanArray(5)
    /** Звёзды войск на скамейке: в бою полосок над ними нет, помним по расстановке. */
    private val benchMem = IntArray(5)

    private suspend fun battleStep(bmp: Bitmap) {
        if (!perms().canControlGame || roundNo == 0 || battleFails >= 3) return
        val now = System.currentTimeMillis()
        val e = DigitReader.elixir(bmp)?.let { purse.see(it, now) }
        val ready = ScreenState.shopReady(bmp)
        val sigs = LongArray(3) { PixelOps.cardSignature(bmp, it) }
        val ids = if (newBrain() && ready) shopIds(bmp, knowledge()) else null
        battleAct?.let { a ->
            val b = a.buy
            if (b != null) {
                // Магазин на миг прячется и от неудачного нажатия, поэтому ждём, что он покажет. На записи 0.15.0 бот так «купил» одну карточку десять раз.
                if (if (b.ids != null) ids != null && ids != b.ids else ready && !close(b.sig, sigs[b.index])) {
                    battleBad = null; battleBadIds = null; if (b.ids != null) onTime()
                    onBought(b); recentBuy = PendingBuy(b.index, b.sig, b.cost, b.trait, b.troopId, now, arrow = b.arrow); if (b.arrow || wood0(bmp) <= battleCount) flying = recentBuy; battleAct = null; battleFails = 0; battleMiss = 0
                    if (b.arrow) {
                        mergesDone++
                        (0 until 5).firstOrNull { held[it]?.troopId == b.troopId && b.troopId != null && benchMem[it] <= 1 }?.let { benchMem[it] = 2 }
                    }
                } else if ((b.early || buyGap < 750f) && ids != null && ids == b.ids && e != null && e >= battleElixir && now - a.at > 450) { battleAct = null; tooEarly()
                } else if (b.ids != null && ids == null && now - a.at < 1500) { return
                } else if (now - a.at > (if (ready) 800 else 2000)) { battleAct = null; battleMiss++; battleBad = b.sig; battleBadIds = b.ids?.let { it to b.index }; if (battleMiss == 2) log("Две карточки подряд не купились — место на скамейке, похоже, кончилось: сначала продаю") } else return
            } else if (ScreenState.slotEmpty(bmp, a.slot)) {
                if (a.slot == 4) edgeSeenAt = 0L
                log("Продан лишний юнит"); traded(benchMem[a.slot], held[a.slot]?.troopId); held[a.slot] = null; prevBench[a.slot] = false; benchMem[a.slot] = 0; fixedSlots -= a.slot; battleAct = null; battleFails = 0; battleMiss = 0
            } else if (now - a.at > 1000) {
                battleAct = null
                // Незнакомец не продался — скорее всего, чучело: дальше крутим без него.
                if (held[a.slot]?.troopId == null) fixedSlots += a.slot else battleFails++
            } else return
        }
        if (e == null || !ready) { battleShop = null; return }
        val wood = benchFight(bmp, now)
        val calm = battleShop?.let { (0..2).all { i -> close(it[i], sigs[i]) } } == true && wood.contentEquals(battleWood)
        battleShop = sigs; battleWood = wood
        if (newBrain() && now - lastBuyTapAt < earlyMs) return
        val early = !calm && ids != null
        if (!calm && !early) return
        if (ids != null && ids == boughtIds && now - (recentBuy?.at ?: 0L) < 900) return
        if (now - (recentBuy?.at ?: 0L) < 900 && boughtShop?.let { (0..2).all { i -> close(it[i], sigs[i]) } } == true) return
        // Карточка не купилась — ждём, пока магазин сменится: он меняется от любой другой покупки.
        val bad = battleBadIds?.let { (l, i) -> i.takeIf { ids == l } } ?: battleBad?.let { b -> (0..2).firstOrNull { close(b, sigs[it]) } }
        if (bad == null) battleBad = null
        for (i in 0 until 5) {
            if (!wood[i]) { held[i] = null; prevBench[i] = false; benchMem[i] = 0; prizeSlots -= i }
            else if (!prevBench[i]) {
                val rb = recentBuy
                val prize = fromSphere(rb, now)
                held[i] = if (!prize && rb != null && now - rb.at < 4000) Held(rb.sig, rb.cost, rb.trait, rb.troopId, rb.at) else null
                prevBench[i] = true; benchMem[i] = if (prize) 3 else 1; if (!prize) flying = null
                if (prize) { prizeSlots += i; prizeFlying = false; log("Награда из шара — в слоте ${i + 1}, не продаю") }
            }
        }
        if (prizeWait(now)) return
        val k = knowledge(); val build = currentBuild(k); val (w, h) = screen()
        val troops = (0..2).map { ids?.let { l -> k.troops[l[it]] } ?: k.known.lookup(sigs[it])?.let { id -> k.troops[id] } ?: matchTroop(k, sigs[it], bmp, it) }
        val shop = (0..2).map { i ->
            val t = troops[i]
            SpinCard(i, t?.id ?: repKey(sigs[i]), t?.cost ?: 3, (early || PixelOps.cardAffordable(bmp, i)) && i != bad, PixelOps.cardMergeArrow(bmp, i), CycleStrategy.inBuild(t?.trait, t?.id, build), prefer(t?.id, k))
        }
        val arrows = shop.filter { it.arrow }.map { it.id }
        val units = (0 until 5).map { i ->
            if (!wood[i]) null else held[i].let { u ->
                val st = benchMem[i].coerceAtLeast(1); val key = benchKey(i)
                SpinUnit(i, key, u?.cost ?: 3, st, CycleStrategy.inBuild(u?.trait, u?.troopId, build), st == 1 && key in arrows, keepSlot(i) || keepGoblin(u?.troopId, st, 0f, k), !keepSlot(i) && st == 1)
            }
        }
        // Покупки не проходят, хотя деньги есть: слот занят тем, чего бот не видит. Считаем скамейку полной, и стратег сначала кого-нибудь продаст.
        val taken = if (battleMiss >= 2) BooleanArray(5) { true } else wood
        val move = (if (newBrain()) battleBrain(taken, shop.mapIndexed { i, c -> c.id.takeIf { i != bad } }, e, build, k, shop.map { it.arrow }) else if (roundNo in 1..5 && mergesDone < SpinPlanner.MERGE_GOAL) SpinPlanner.cycle(shop, units, emptyList(), e, false)
            else SpinPlanner.decide(shop, units, ownCopies, e, emptyList(), late = true))
        if (edgeInFight(k, wood, w, h, now)) return
        if (move == null) return
        controller.transition(AgentState.ANALYZING)
        com.mergetacticsai.record.ScreenRecorder.note("БОЙ р$roundNo слияний=$mergesDone эликсир=$e | магазин: " + shop.joinToString(", ") { "${it.id}${it.cost}${if (it.affordable) "+" else "-"}${if (it.arrow) "↑" else ""}" } +
            " | скамейка: " + units.joinToString(", ") { u -> u?.let { "${it.id}" + "*".repeat(it.stars) } ?: "·" } + " → " + move)
        when (move) {
            is SpinAction.Buy -> {
                val t = troops[move.index]
                if (act { GestureController.tap(ScreenRegions.cardX[move.index] * w, ScreenRegions.CARD_Y * h) }) {
                    log("Во время боя, ${move.reason}: покупаю «${t?.name ?: "карточка ${move.index + 1}"}»")
                    boughtShop = sigs; boughtIds = ids; tapped(); battleCount = wood.count { it }; battleElixir = e
                    val sig = if (early) t?.id?.let { calmSig[it] } ?: sigs[move.index] else sigs[move.index]
                    battleAct = BattleAct(PendingBuy(move.index, sig, t?.cost, t?.trait?.takeIf { it.isNotEmpty() }, t?.id, now, arrow = if (newBrain()) hand.paired(move.index) else shop[move.index].arrow, ids = ids, early = early), -1, System.currentTimeMillis())
                }
            }
            is SpinAction.Sell -> if (act { GestureController.drag(ScreenRegions.benchX[move.slot] * w, ScreenRegions.BENCH_Y * h, ScreenRegions.SELL_X * w, ScreenRegions.SELL_Y * h, if (battleFails > 0) 300 else FAST_DRAG) }) {
                log("Во время боя продаю «${held[move.slot]?.troopId?.let { k.troops[it]?.name } ?: "войско"}» (слот ${move.slot + 1}): ${move.reason}")
                held[move.slot]?.troopId?.let { s12(it) }?.let { purse.sold(e, Hand.refund(it, benchMem[move.slot].coerceIn(1, 4)), now) }
                battleAct = BattleAct(null, move.slot, System.currentTimeMillis())
            }
            else -> return
        }
        delay(Timing.buyDelayMs)
    }

    /**
     * «Зеркальная скамейка»: копию войска игра даёт в конце боя, поэтому пустой крайний слот — потерянная копия. В записи 221938 он остался пустым в раундах 1 и 3.
     * В бою полосок над скамейкой нет, и обмен двух войск было бы не проверить, а вот перенос на пустое место виден.
     */
    private fun edgeInFight(k: LoopKnowledge, wood: BooleanArray, w: Int, h: Int, now: Long): Boolean {
        if (mod != com.mergetacticsai.strategy.Mod.ECHO_BENCH || !newBrain() || echoFails >= 2) return false
        if (echoAt > 0L) { if (now - echoAt < 600) return true; echoAt = 0L; if (!wood[4]) { echoFails++; held[4] = null; prevBench[4] = false } else echoFails = 0; return false }
        if (wood[4]) return false
        val i = (0 until 4).filter { wood[it] && it !in fixedSlots && held[it]?.troopId != null }.mapNotNull { s -> (0 until hand.n).firstOrNull { handRef[it] == 100 + s }?.let { s to brain.edgeWorth(hand, it) } }.maxByOrNull { it.second }?.first ?: return false
        if (!act { GestureController.drag(ScreenRegions.benchX[i] * w, ScreenRegions.BENCH_Y * h, ScreenRegions.benchX[4] * w, ScreenRegions.BENCH_Y * h) }) return false
        held[4] = held[i]; benchMem[4] = benchMem[i]; prevBench[4] = true; held[i] = null; benchMem[i] = 0; prevBench[i] = false; echoAt = now; echoFrom = -1
        log("Во время боя «${k.troops[held[4]?.troopId]?.name}» — в крайний слот: копию игра даёт после боя")
        return true
    }

    /** Раунд, в котором уже написали, что придерживаем магазин. */
    private var heldRound = 0
    /** Ход нового стратега в бою: поле занято сражением, доступны магазин и скамейка. */
    private fun battleBrain(bench: BooleanArray, shop: List<String?>, e: Int, build: Build, k: LoopKnowledge, arrows: List<Boolean>): SpinAction? {
        fillHand(List(HexGrid.cells.size) { false }, bench, { benchMem[it].coerceAtLeast(1) }, shop, e, true, 15f, true, build, k, arrows)
        brain.bold = 1f
        val prize = spheres.isNotEmpty() && sphereRuns >= 3 && System.currentTimeMillis() >= sphereRestUntil
        if (prize && slotWanted) return brain.spare(hand).takeIf { it >= 0 }?.let { SpinAction.Sell(handRef[it] - 100, "место для награды из шара") }
        val t = brain.decide(hand)
        if (t.kind == Turn.Kind.WAIT && heldRound != roundNo && brain.holdFirst(hand)) {
            heldRound = roundNo
            log("Дальше не кручу: магазин (${shop.joinToString { it?.let { x -> k.troops[x]?.name } ?: "?" }}) придержу для первой покупки следующего раунда")
        }
        if (prize && t.kind == Turn.Kind.BUY && bench.count { it } == 4 && !hand.paired(t.a)) return null
        return when (t.kind) {
            Turn.Kind.BUY -> SpinAction.Buy(t.a, if (hand.paired(t.a)) "слияние" else "ищу пару")
            Turn.Kind.SELL -> handRef[t.a].takeIf { it >= 100 }?.let { SpinAction.Sell(it - 100, "эликсир сейчас нужнее") }
            else -> null
        }
    }

    /** Матч закончился или начался новый: всё, что бот помнил о поле и скамейке, больше не верно. */
    private fun forgetMatch() {
        if (roundNo != 0) { if (place > 0) noteResult(if (place == 1) ownHp else 0); reportMatch() }
        roundNo = 0; roundSeen = 0; foeReady = 0; placedAt.clear(); mergesDone = 0; glowBench = false; abandoned.clear(); elixirCache = null; lastInMatchAt = 0L; metaTeam = null
        board.clear(); held.fill(null); gift = 0; giftVotes.fill(0); emblem = -1; emblemOn = null; gears.clear(); worn.clear(); duchessSaid = false; daggerRound = 0; muted.clear(); axeRound = 0; axeHere = false; firstBuy = null; comboBad = 0; shopSince = 0L; hpVotes = 0; echoFails = 0; echoAt = 0L; prevBench = BooleanArray(5); ownedSigs.clear(); autoBuild = Build(emptySet()); wasDeploy = false; recentBuy = null; guess = null; lastRoundAt = 0L
        equipped.clear(); pendingItem = null; itemFails = 0; itemFrames = 0; benchMem.fill(0)
        fixed.clear(); fixedSlots.clear(); prizeSlots.clear(); dummyBench.clear(); dummyCells.clear(); flying = null; boughtIds = null; mod = com.mergetacticsai.strategy.Mod.NONE; modSeen = mod; modVotes = 0; modLogged = false; fight.mod = mod; tile = null; tileVotes = 0; building = 0; trades = 0; sphereTapAt = 0L; prizeFlying = false; slotSellFails.fill(0); strangeSince.clear(); strangeTries.clear(); movedTo.clear(); against = null
        foes.clear(); names.clear(); foeId = null; foeDone = 0; foeStart = 0L; foeCount = 0; foeQueue.clear(); hold = false; ownHp = 0; foeUnits.clear(); peeking = false; peekRound = 0; peekFails = 0; dummyRound = 0; sphereRuns = 0; spheres = emptyList(); slotWanted = false; votes.clear(); agreed.clear(); foeVotes.clear()
    }

    /** Занятые слоты скамейки. Полоску войска на миг закрывают вспышки, поэтому помним её полсекунды, пока не видно дерева. */
    private fun benchNow(bmp: Bitmap, now: Long): BooleanArray {
        val bar = ScreenState.benchBars(bmp)
        return BooleanArray(5) {
            if (bar[it]) barSeenAt[it] = now
            now - barSeenAt[it] < 500 && PixelOps.woodFraction(bmp, it) < 0.9f
        }
    }

    /** Кто стоял в слоте, который только что опустел. */
    private val ghost = arrayOfNulls<Held>(5)
    private val ghostAt = LongArray(5)

    /** Следим, какая карточка попала в какой слот скамейки (нужно, чтобы знать свойство и цену юнита). */
    private fun trackBench(bmp: Bitmap, bench: BooleanArray, now: Long) {
        for (i in 0 until 5) {
            if (!bench[i]) {
                // Слот точно пуст, только когда видно дерево или подсветку. В начале раунда всё проявляется постепенно:
                // полосок ещё нет, а войска на скамейке те же — их названия не забываем.
                // Подсветка бывает и другого цвета: полторы секунды без полоски в расстановке — тоже пусто.
                val long = now - maxOf(barSeenAt[i], deploySince) > 1500
                if (long || ScreenState.slotEmpty(bmp, i)) { if (held[i] != null && pendingSell?.slot != i && pendingPlace?.slot != i) { ghost[i] = held[i]; ghostAt[i] = now }; held[i] = null; prevBench[i] = false; fixedSlots -= i; prizeSlots -= i; dummyBench -= i; slotSellFails[i] = 0; strangeTries.remove(100 + i) }
                continue
            }
            if (!prevBench[i]) {
                // Войско появляется на скамейке раньше, чем покупка успевает подтвердиться.
                val rb = pendingBuy ?: recentBuy
                // Вспышка слияния на миг открывает доски. Вернулось войско с двумя и больше звёздами — это прежний хозяин слота, а не новая покупка.
                val was = ghost[i]?.takeIf { now - ghostAt[i] < 2500 }
                val merged = was != null && ScreenState.benchStars(bmp)[i].let { it >= 2 || (it == 0 && rb?.troopId == was.troopId) }
                val prize = !merged && fromSphere(rb, now)
                if (prize) { prizeSlots += i; prizeFlying = false }
                held[i] = if (merged) was else if (!prize && rb != null && now - rb.at < 4000) Held(rb.sig, rb.cost, rb.trait, rb.troopId, rb.at) else null
                ghost[i] = null
                prevBench[i] = true
                if (!merged && !prize) flying = null
            }
        }
        _info.value = _info.value.copy(bench = bench.count { it }, bought = ownedSigs.size)
    }

    private var planDetails = ""
    private var planReason = ""

    private fun keyName(key: String, k: LoopKnowledge): String = k.troops[key]?.name ?: "войско без названия"

    private fun decisionDetails(s: List<com.mergetacticsai.strategy.Scenario>, bias: Map<String, Double>, env: Env): String =
        buildString {
            appendLine("Эликсир: ${env.elixir ?: "не прочитан"}, доход: ${env.income}, раундов осталось: ${env.roundsLeft}")
            s.sortedByDescending { it.value }.forEach { appendLine("Сценарий: ${it.label} — ${AdaptivePlanner.fmt(it.value)}") }
            if (bias.isNotEmpty()) appendLine("Поправки по соперникам действуют на ${bias.size} карт(ы)")
            append("Шансы выпадения и сила звёзд — допущения, не проверенные по игре")
        }

    private var fieldFrame: Bitmap? = null
    private var fieldNow: Map<HexCell, Int> = emptyMap()
    private val missingSince = HashMap<Int, Long>()
    private val cellSeenAt = LongArray(HexGrid.cells.size)

    /** Занятые клетки по полоскам здоровья; заодно запоминаем звёзды. Кадр разбирается один раз. */
    private fun occupiedCells(bmp: Bitmap): List<Boolean> {
        if (fieldFrame !== bmp) {
            fieldFrame = bmp; fieldNow = ScreenState.field(bmp)
            // Надпись «Скамейка заполнена» закрывает полоски первого ряда: войска, которых бот знает, считаем стоящими на месте.
            if (board.isNotEmpty() && ScreenState.bannerShown(bmp)) fieldNow = board.entries.associate { (ix, u) -> HexGrid.cells[ix].toHex() to u.stars } + fieldNow
            val now = System.currentTimeMillis()
            HexGrid.cells.forEachIndexed { i, c -> if (c.toHex() in fieldNow) cellSeenAt[i] = now }
        }
        return HexGrid.cells.map { it.toHex() in fieldNow }
    }

    /** Сверяем память о поле с экраном. Вспышка слияния на миг прячет полоску, поэтому забываем войско не сразу. */
    private fun syncBoard(occupied: List<Boolean>) {
        identifyMerged()
        val now = System.currentTimeMillis()
        for (ix in board.keys.toList()) {
            if (occupied.getOrElse(ix) { false }) {
                missingSince.remove(ix)
                val seen = fieldNow[HexGrid.cells[ix].toHex()] ?: 0
                val u = board.getValue(ix)
                if (seen > 0 && seen != u.stars) board[ix] = PlacedUnit(u.troopId, seen)
            } else {
                // Само войско с поля не пропадает: либо слилось с купленным, либо полоску закрыла надпись. Второе — не повод его забывать.
                val gone = recentBuy?.let { it.troopId == board.getValue(ix).troopId && now - it.at < 4000 } == true
                if (now - missingSince.getOrPut(ix) { now } > (if (gone) 900 else 3500)) { board.remove(ix); missingSince.remove(ix) }
            }
        }
        for (ix in HexGrid.cells.indices) if (now - cellSeenAt[ix] > 1500 && now - deploySince > 1500) { fixed -= ix; dummyCells -= ix; strangeTries.remove(ix) }
    }

    /**
     * Куда попала покупка. Пока на поле есть место, игра сама ставит новое войско на поле, минуя скамейку: новая занятая клетка — это оно.
     * При слиянии ([merge]) — незнакомое войско, у которого прибавилась звезда.
     */
    private class Guess(val id: String, val before: Map<HexCell, Int>, val at: Long, val merge: Boolean)
    private var guess: Guess? = null

    private fun identifyMerged() {
        val g = guess ?: return
        if (System.currentTimeMillis() - g.at > 3000) { guess = null; return }
        for ((ix, c) in HexGrid.cells.withIndex()) {
            if (ix in board || ix in dummyCells || ix == pendingPlace?.cell || ix == pendingRelocate?.to) continue
            val s = fieldNow[c.toHex()] ?: continue; val was = g.before[c.toHex()]
            val hit = if (was == null) !g.merge else g.merge && was in 1..3 && s == was + 1
            if (hit) { board[ix] = PlacedUnit(g.id, s.coerceAtLeast(1)); guess = null; flying = null; return }
        }
    }

    private var rewardAt = 0L
    private var rewardSince = 0L
    private var rewardTries = 0
    private var badgeFrames = 0
    private var badgeAt = 0L
    private var badgeSince = 0L
    private var rewardSeen: List<com.mergetacticsai.strategy.Reward>? = null
    /** Снаряжение, которое выбрали в награду, а картинку ячейки бот ещё не знает. */
    private val gears = ArrayList<String>()

    /** Окно выбора награды закрывает поле и счётчик. Обе награды узнаём по картинке и берём ту, что ценнее ([com.mergetacticsai.strategy.Rewards]). */
    private suspend fun handleReward(bmp: Bitmap): Boolean {
        val k = knowledge()
        val now = System.currentTimeMillis()
        if (!ScreenState.rewardOpen(bmp)) {
            rewardTries = 0; rewardSince = 0L; rewardSeen = null
            // Знак задания над правителем светится жёлтым — открываем выбор награды. В последние секунды расстановки не отвлекаемся.
            badgeFrames = if (ScreenState.questReady(bmp)) badgeFrames + 1 else 0
            val busy = wasDeploy && ScreenState.timeLeft(bmp) * phaseSecs(roundNo) < 7f
            if (badgeFrames == 0) badgeSince = 0L else if (badgeSince == 0L) badgeSince = now
            // Пока знак вспыхивает, нажатие пропадает: на трёх последних записях окно каждый раз открывалось только со второго раза, через 2,5 с.
            if (badgeFrames >= 2 && now - badgeSince > 1000 && !busy && now - badgeAt > 900 && perms().canControlGame) {
                badgeAt = now
                val (w, h) = screen()
                if (GestureController.tap(ScreenState.QUEST_X * w, ScreenState.QUEST_Y * h)) log("Задание выполнено — открываю награду над правителем")
                delay(250)
                return true
            }
            return false
        }
        if (rewardSince == 0L) rewardSince = now
        // Картинки наград появляются с анимацией: сразу после открытия их ещё не различить.
        val two = List(2) { com.mergetacticsai.vision.RewardEye.read(bmp, it, k.matcher) }
        // Две одинаковые награды не предлагают: значит, картинки ещё проявляются.
        val clear = two == rewardSeen && two.none { it.kind == "?" } && two[0] != two[1]; rewardSeen = two
        if (now - rewardSince < (if (clear) 450 else 900)) return true
        if (now - rewardAt < 1200 || !perms().canControlGame) return true
        rewardAt = now
        // Если нажатие не сработало, пробуем вторую награду.
        val worth = two.map { r -> val id = r.troop
            com.mergetacticsai.strategy.Rewards.worth(r, id != null && (board.values.any { it.troopId == id } || held.any { it?.troopId == id }),
                id != null && (if (k.placeSel.isEmpty() && k.policy.traits.isEmpty()) id in Brain.PRO else CycleStrategy.inBuild(k.troops[id]?.trait, id, currentBuild(k))), if (r.kind == "emblem") brain.traitGain(hand, r.trait) else 0f, roundNo) }
        val best = if (two.all { it.kind == "?" }) ScreenState.bestReward(bmp) else if (worth[1] > worth[0]) 1 else 0
        val pick = if (rewardTries % 2 == 0) best else 1 - best
        rewardTries++
        val (w, h) = screen()
        if (GestureController.tap(ScreenState.REWARD_X * w, ScreenState.rewardY[pick] * h)) {
            log("Выбираю награду: ${two[pick].title} (вторая — ${two[1 - pick].title})")
            when (two[pick].kind) { "emblem" -> emblem = two[pick].trait; "axe", "sword", "lance", "hook", "shield", "blessing", "l_axe", "l_shield", "dagger" -> gears += two[pick].kind }
        }
        delay(300)
        return true
    }

    private fun close(a: Long, b: Long) = java.lang.Long.bitCount(a xor b) <= CardMemory.MAX_DIST

    /** Свойство войска на поле: настоящее из базы или со значка на карточке. */
    private fun fieldTrait(u: PlacedUnit, k: LoopKnowledge): String? =
        if (FieldFixer.isPseudo(u.troopId)) u.troopId.removePrefix(FieldFixer.TRAIT_PREFIX)
        else k.troops[u.troopId]?.trait?.takeIf { it.isNotEmpty() }

    /**
     * Сколько РАЗНЫХ войск каждого свойства у нас сейчас (скамейка и поле вместе): это то, что можно собрать.
     * Проданные не считаются, копии одного войска и слияния считаются один раз.
     */
    private fun ownedTraitCounts(extraKey: String? = null, extraTrait: String? = null): Map<String, Int> {
        val k = knowledge()
        val byKey = HashMap<String, String>()
        for (i in 0 until 5) {
            val h = held[i] ?: continue
            val t = h.trait?.takeIf { it.isNotEmpty() } ?: continue
            val key = benchKey(i) ?: continue
            byKey[key] = t
        }
        for (u in board.values) {
            val t = fieldTrait(u, k) ?: continue
            byKey[u.troopId] = t
        }
        if (extraKey != null && !extraTrait.isNullOrEmpty()) byKey[extraKey] = extraTrait
        return byKey.values.groupingBy { it }.eachCount()
    }

    /** Так считает игра для порогов свойств: только войска на поле, которых выставил бот. */
    private fun fieldTraitCounts(): Map<String, Int> {
        val k = knowledge()
        val byKey = HashMap<String, String>()
        for (u in board.values) {
            val t = fieldTrait(u, k) ?: continue
            byKey[u.troopId] = t
        }
        return byKey.values.groupingBy { it }.eachCount()
    }

    private fun traitName(id: String, k: LoopKnowledge) = k.traits.firstOrNull { it.id == id }?.name ?: id

    /** После подтверждённой покупки: учитываем войско и показываем прогресс синергии. */
    private fun onBought(p: PendingBuy) {
        val k = knowledge()
        if (ownedSigs.none { close(it.first, p.sig) }) ownedSigs += p.sig to (p.trait ?: "")
        p.troopId?.let { owned += it }
        // Цена — это эликсир (капля на карточке), свойство — значок на карточке, а число войск свойства — отдельная величина.
        val name = p.troopId?.let { k.troops[it]?.name } ?: "карточка ${p.index + 1}"
        val price = p.cost?.let { "цена $it эликсира" } ?: "цена не прочитана"
        val trait = p.trait?.takeIf { it.isNotEmpty() }
        if (trait == null) { log("Куплено: «$name», $price"); return }
        val total = ownedTraitCounts(p.troopId ?: repKey(p.sig), trait)[trait] ?: 0
        val onField = fieldTraitCounts()[trait] ?: 0
        val tiers = k.traits.firstOrNull { it.id == trait }?.tiers ?: emptyList()
        val next = tiers.firstOrNull { it > onField }
        log("Куплено: «$name», $price, свойство «${traitName(trait, k)}». " +
            "Разных войск этого свойства: на поле $onField" + (next?.let { " (до порога $it нужно ещё ${it - onField})" } ?: " (порог максимальный)") +
            ", вместе со скамейкой $total")
    }

    /** Узнаём войско по эталонам из фото каталога; результат запоминаем по отпечатку карточки. */
    private fun matchTroop(k: LoopKnowledge, sig: Long, bmp: Bitmap, index: Int): com.mergetacticsai.data.Troop? {
        val m = k.matcher ?: return null
        val cached = matchCache.entries.firstOrNull { close(it.key, sig) }
        val id = if (cached != null) cached.value else m.match(bmp, index).also { matchCache[sig] = it }
        return id?.let { k.troops[it] }
    }

    /** Сколько копий каждого войска есть (2★ — две копии): по этому ИИ решает, какой состав ближе. */
    private fun ownedWeights(): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (i in 0 until 5) held[i]?.troopId?.let { out[it] = (out[it] ?: 0) + 1 }
        for (u in board.values) out[u.troopId] = (out[u.troopId] ?: 0) + (1 shl (u.stars - 1).coerceIn(0, 3))
        return out
    }

    /** Карта игрока важнее; если её нет, расставляем по найденному составу. */
    private fun positionNow(layout: Boolean = true): PositionContext {
        val p = position()
            .let { PositionContext(it.enemy, ranges + it.radii, it.speeds, it.stats, it.marks, it.combat, it.plan) }
        val m = metaTeam ?: return p
        if (p.plan.isNotEmpty() || !layout) return p
        return PositionContext(p.enemy, p.radii, p.speeds, p.stats, p.marks, p.combat, m.layout)
    }

    private fun currentBuild(k: LoopKnowledge): Build {
        val sel = k.policy.traits
        metaTeam = metaTeam?.takeIf { sel.isEmpty() && k.placeSel.isEmpty() }
        if (k.placeSel.isNotEmpty()) return Build(sel, k.placeSel)
        // У войска два свойства, а карточка несёт только первое: второе учитываем списком войск.
        if (sel.isNotEmpty()) return Build(sel, k.troops.values.filter { !it.legacy && it.trait2 in sel }.map { it.id }.toSet())
        if (k.meta.isNotEmpty()) {
            val learned = k.known.learnedIds()
            val next = MetaAdvisor.pick(k.meta, ownedWeights(), metaTeam) { it in learned || k.matcher?.ids?.contains(it) == true }
            if (next != null) {
                if (next !== metaTeam && !newBrain()) log("ИИ собирает состав: " + next.troops.joinToString { k.troops[it]?.name ?: it })
                metaTeam = next
                return Build(emptySet(), next.troops)
            }
        }
        if (!autoBuild.found) {
            val found = CycleStrategy.detectBuild(emptySet(), ownedTraitCounts())
            if (found.found) {
                autoBuild = found
                log("Сборка найдена: " + found.traits.joinToString { traitName(it, k) })
            }
        }
        return autoBuild
    }

    /** Идентификатор войска для поля: настоящий id, а если карточка не узнана — по свойству со значка ("trait:clan"). */
    private fun idOf(troopId: String?, trait: String?): String? =
        troopId ?: trait?.takeIf { it.isNotEmpty() }?.let { FieldFixer.pseudoId(it) }

    private fun unitName(k: LoopKnowledge, u: PlacedUnit): String =
        if (u.troopId == FOREIGN) "чужое войско"
        else k.troops[u.troopId]?.name ?: if (FieldFixer.isPseudo(u.troopId)) "войско (${traitName(u.troopId.removePrefix(FieldFixer.TRAIT_PREFIX), k)})" else u.troopId

    private fun heldFor(u: PlacedUnit, k: LoopKnowledge): Held =
        if (u.troopId == FOREIGN) Held(null, null, null, null)
        else if (FieldFixer.isPseudo(u.troopId)) Held(null, null, u.troopId.removePrefix(FieldFixer.TRAIT_PREFIX), null)
        else Held(null, k.troops[u.troopId]?.cost, k.troops[u.troopId]?.trait?.takeIf { it.isNotEmpty() }, u.troopId)

    /**
     * Эликсир с экрана: читаем не чаще раза в 1,2 с; после покупки значение уменьшаем на цену.
     * Если прочитать не вышло, пользуемся прошлым значением, пока оно не старше 15 с.
     */
    private suspend fun elixirNow(bmp: Bitmap, now: Long): Int? {
        DigitReader.elixir(bmp)?.let { elixirCache = it to now; digitsAt = now; return it }
        val c = elixirCache
        val stale = c?.takeIf { now - it.second < 15000 }?.first
        if (c != null && now - c.second < 1200) return c.first
        // Цифра на миг сжимается при изменении — это не повод ждать медленное распознавание.
        if (now - digitsAt < 2500 || now - elixirTryAt < 1200) return stale
        elixirTryAt = now
        val e = ocr.readElixir(bmp)
        if (e != null) { elixirCache = e to now; return e }
        if (now - elixirRawLogAt > 20000) { elixirRawLogAt = now; log("Эликсир не прочитан, распознавание увидело: «${ocr.lastRaw}»") }
        return stale
    }

    /** Ключ войска для подсчёта копий: настоящий id, а если карточка не узнана — по отпечатку. */
    private fun repKey(sig: Long): String = "sig:" + (ownedSigs.firstOrNull { close(it.first, sig) }?.first ?: sig)

    private fun benchKey(i: Int): String? {
        val h = held[i] ?: return null
        return h.troopId ?: h.sig?.let { repKey(it) }
    }

    private class Acc(val key: String, val troopId: String?, val trait: String?, val cost: Int?) {
        var ones = 0
        var twos = 0
    }

    /** Линии прокачки: сколько копий каждого войска у нас на скамейке и на поле. */
    private fun buildLines(k: LoopKnowledge, bench: BooleanArray, twoStar: BooleanArray): List<Line> {
        val acc = LinkedHashMap<String, Acc>()
        for (i in 0 until 5) {
            if (!bench[i]) continue
            val key = benchKey(i) ?: continue
            val h = held[i]
            val a = acc.getOrPut(key) { Acc(key, h?.troopId, h?.trait, h?.cost) }
            if (twoStar[i]) a.twos++ else a.ones++
        }
        for (u in board.values) {
            if (FieldFixer.isPseudo(u.troopId) || u.stars >= 3) continue
            val t = k.troops[u.troopId]
            val a = acc.getOrPut(u.troopId) { Acc(u.troopId, u.troopId, t?.trait?.takeIf { it.isNotEmpty() }, t?.cost) }
            if (u.stars >= 2) a.twos++ else a.ones++
        }
        return acc.values.map { Line(it.key, it.troopId, it.trait, it.cost, it.ones, it.twos) }
    }

    /**
     * Освобождает место на поле для [bu] из сборки: лишнего (не из сборки) убирает с поля —
     * на свободный слот скамейки, а если скамейка полна, продаёт. Результат проверяется на следующих кадрах.
     */
    private suspend fun sellFromField(ix: Int, name: String, reason: String, w: Int, h: Int): Boolean {
        val c = HexGrid.cells[ix]
        // Берёмся за тело войска, оно чуть выше центра клетки.
        val x = c.x * w; val y = (c.y - 0.012f) * h
        val tries = fieldSellFails[ix] ?: 0
        val ok = act {
            if (tries == 0) GestureController.drag(x, y, ScreenRegions.SELL_X * w, ScreenRegions.SELL_Y * h, 160)
            // Быстрое перетаскивание не сработало: сначала удерживаем, потом тянем медленнее.
            else GestureController.holdDrag(x, y, ScreenRegions.SELL_X * w, ScreenRegions.SELL_Y * h, 150L * tries, 400, 120)
        }
        if (!ok) return false
        log("Продаю с поля «$name» (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1}): $reason")
        val jid = journal?.log("SELL", "Продажа с поля: «$name»", reason, planDetails, "PLANNED") ?: -1L
        pendingFieldSell = PendingFieldSell(ix, System.currentTimeMillis(), name, jid)
        delay(Timing.sellDelayMs)
        return true
    }

    /** Есть ли в магазине стрелка, для которой мы не знаем пары: тогда парой может быть незнакомое войско на поле. */
    private fun unexplained(arrows: Set<String>): Boolean =
        arrows.any { id -> board.values.none { it.troopId == id && it.stars == 1 } && (0 until 5).none { benchKey(it) == id } }

    /** Клетки с войсками, которых бот не узнал: 1★ и 2★, если это не может быть половиной пары из магазина. 3★ не трогаем. */
    private fun strangers(occupied: List<Boolean>, arrowInShop: Boolean): List<Int> = occupied.indices.filter { ix ->
        val s = fieldNow[HexGrid.cells[ix].toHex()] ?: 0
        // Клетка только что занята — это ещё не разобранная покупка, а не чужое войско.
        val fresh = guess?.let { HexGrid.cells[ix].toHex() !in it.before } == true
        occupied[ix] && !fresh && ix !in board && ix !in fixed && (fieldSellFails[ix] ?: 0) < 3 && (s == 2 || (s == 1 && !arrowInShop))
    }

    private suspend fun trySwap(k: LoopKnowledge, build: Build, bu: BenchUnit, bench: BooleanArray, bmp: Bitmap, w: Int, h: Int, now: Long, pairs: Set<String>): Boolean {
        val tid = idOf(bu.troopId, bu.trait) ?: return false
        if (swapFails >= 3 && now - lastSwapAt > 5000) swapFails = 0
        if (swapFails >= 3 || now - lastSwapAt < 700) return false
        // До боя пара секунд: продать успеем, а поставить замену — уже нет.
        if (ScreenState.timeLeft(bmp) < 0.1f) return false
        val occupied = occupiedCells(bmp)
        syncBoard(occupied)
        val plan = positionNow().plan
        val troopTrait: (String) -> String? = { k.troops[it]?.trait?.takeIf { t -> t.isNotEmpty() } }
        val traitOf: (String) -> String? = { FieldFixer.traitOf(it, troopTrait) }
        val costOf: (String) -> Int? = { k.troops[it]?.cost }
        val incoming = PlacedUnit(tid, if (bu.twoStar) 2 else 1)

        // 3★ ради одиночки из сборки не снимаем: войско сборки должно быть хотя бы вчетверо слабее, не больше.
        fun worthy(out: PlacedUnit) = value(k.troops[incoming.troopId]?.cost ?: 2, incoming.stars) * 4 >= value(k.troops[out.troopId]?.cost ?: 2, out.stars)
        // Сначала те, кто заведомо не нужен сборке; если таких нет — слабее входящего по важности (прежнее правило).
        // Выбрана «сборка на 7 карт» — войска из неё с поля не убираем никогда (прежнее правило «слабее входящего» отключено).
        val strict = k.placeSel.isNotEmpty()
        var found: FieldFixer.Victim? = FieldFixer.pickUnneeded(board, occupied, build, plan, troopTrait, costOf, fieldSellFails.filterValues { it >= 3 }.keys + fixed + board.keys.filter { hasItem(it) }, pairs)
            ?.takeIf { worthy(it.unit) }
        // Точно лишнего продаём сразу: и место, и эликсир. Узнанных нет — берём незнакомого.
        val name0 = unitName(k, incoming)
        found?.let { lastSwapAt = now; return sellFromField(it.cellIndex, unitName(k, it.unit), "место для «$name0» из сборки", w, h) }
        strangers(occupied, unexplained(pairs)).filter { (fieldNow[HexGrid.cells[it].toHex()] ?: 0) <= incoming.stars }
            .minByOrNull { fieldNow[HexGrid.cells[it].toHex()] ?: 0 }?.let { lastSwapAt = now; return sellFromField(it, "незнакомое войско", "место для «$name0» из сборки", w, h) }
        if (found == null && !strict) {
            found = SwapPlanner.pickVictim(
                board.filterValues { !FieldFixer.isPseudo(it.troopId) || FieldFixer.isUnneeded(it, build, plan, troopTrait) },
                occupied, incoming, build, plan, traitOf, costOf, badCells,
            )?.takeIf { worthy(it.unit) && !hasItem(it.cellIndex) && it.cellIndex !in fixed }?.let { FieldFixer.Victim(it.cellIndex, it.unit) }
        }
        // Поле занято войсками, которых бот не ставил (стояли раньше или поставлены вручную): при выбранной сборке снимаем и их.
        var foreign = false
        val victim = found

        val name = unitName(k, incoming)
        if (victim == null) {
            if (now - noVictimLogAt > 15000) {
                noVictimLogAt = now
                log("Поле заполнено, «$name» из сборки ждёт на скамейке, но убирать некого: на поле нет войск, которые не нужны сборке")
            }
            return false
        }
        val cell = HexGrid.cells[victim.cellIndex]
        val vName = unitName(k, victim.unit)
        val where = "ряд ${cell.row - HexGrid.FIRST_ROW + 1}, клетка ${cell.col + 1}"
        lastSwapAt = now
        if (foreign) foreignRemoved++
        val freeSlot = bench.indexOfFirst { !it }
        if (freeSlot >= 0) {
            val ok = act { GestureController.drag(cell.x * w, cell.y * h, ScreenRegions.benchX[freeSlot] * w, ScreenRegions.BENCH_Y * h, 450) }
            if (ok) {
                log("Поле заполнено — переношу лишнего «$vName» ($where) на скамейку (слот ${freeSlot + 1}), чтобы поставить «$name» из сборки")
                pendingBoardMove = PendingBoardMove(victim.cellIndex, freeSlot, now, victim.unit)
            }
            return ok
        }
        // Скамейка полна: продаём прямо с поля. UnitRemover сам пробует способы по очереди и проверяет результат.
        var result: RemoveResult? = null
        act {
            log("Поле и скамейка заполнены — продаю лишнего «$vName» ($where), чтобы поставить «$name» из сборки")
            val remover = UnitRemover(
                AndroidRemoverIO(frame, screen, ocr), sellStore, journal, log,
                alive = { controller.state.value == AgentState.EXECUTING },
            )
            result = remover.remove(RemoveRequest(victim.cellIndex, victim.unit.troopId, vName, unneeded = true))
            result?.success == true
        }
        val r = result ?: return false
        if (r.success) {
            board.remove(victim.cellIndex); swapFails = 0; boardFullHint = false
            placeGate.reset(); counter = null; counterAt = 0L; elixirCache = null
            lastSwapAt = System.currentTimeMillis(); ignoreFullUntil = lastSwapAt + 2500
            log("Убрал с поля «$vName» — место свободно")
        } else if (!r.aborted) {
            swapFails++
            log("Не удалось убрать войско с поля (попытка $swapFails из 3)" + (r.blocked?.let { ": $it" } ?: ""))
        }
        // Жесты уже могли изменить экран: этот кадр дальше не используем.
        return r.attempts > 0 || r.success
    }

    private suspend fun step(bmp: Bitmap) {
        val inMatch = ScreenState.inMatch(bmp)
        if (_info.value.inMatch != inMatch) _info.value = _info.value.copy(inMatch = inMatch)
        val nowMatch = System.currentTimeMillis()
        // Арены нет несколько секунд — матч закончился, следующий начинаем с чистого листа.
        if (inMatch || ScreenState.arenaVisible(bmp)) arenaAt = nowMatch
        else if (place == 0 && roundNo > 0 && arenaAt != 0L && nowMatch - arenaAt < 60_000) readPlace(bmp, nowMatch)
        if (roundNo != 0 && nowMatch - arenaAt > 4000) {
            log("Матч закончился"); forgetMatch()
        }
        if (handleEnd(bmp, nowMatch)) return
        if (inMatch) { endTries = 0; leftAt = 0L; place = 0; placeTry = 0 }
        if (!inMatch) {
            // Во время боя скамейка скрыта, и «не в матче» мигает каждый раунд. Новый матч — только после 100 с без матча.
            if (roundNo != 0 && lastInMatchAt != 0L && nowMatch - lastInMatchAt > 100_000) forgetMatch()
            return
        }
        lastInMatchAt = nowMatch
        // На экране чужое поле: ничего своего на нём нет, поэтому ни смотреть, ни нажимать нельзя.
        if (ScreenState.backButton(bmp)) { if (wasDeploy) lastDeployAt = nowMatch; if (peeking) leavePeek(); return }
        if (straightenPopup(bmp, nowMatch)) return
        if (handleReward(bmp)) return
        if (handleOrb(bmp)) return
        readMod(bmp, nowMatch)

        // Счётчик N/M виден только в расстановке; одиночное срабатывание в бою отсекаем тремя кадрами подряд.
        deployFrames = if (ScreenState.isDeploy(bmp)) deployFrames + 1 else 0
        if (deployFrames > 0) lastDeployAt = nowMatch
        // Подпись «Готовься сражаться!» или «Сражение» прочитана — ждать, не моргнул ли счётчик, незачем.
        val over = ScreenState.phase(bmp).let { it == ScreenState.Phase.READY || it == ScreenState.Phase.FIGHT }
        val deploy = !over && if (wasDeploy) nowMatch - lastDeployAt < 700 else deployFrames >= 3
        if (_info.value.deploy != deploy) _info.value = _info.value.copy(deploy = deploy)
        if (!deploy) {
            controller.transition(AgentState.WAITING_FOR_BATTLE)
            if (wasDeploy) {
                wasDeploy = false; blockedCard = null; buyFails = 0
                badCells.clear(); placeGate.reset(); pairSince.clear(); mergeTries.clear()
                pendingBuy = null; pendingPlace = null; pendingSell = null
                swapFails = 0; boardFullHint = false; ignoreFullUntil = 0L
                pendingFieldSell = null; fieldSellFails.clear()
                pendingBoardMove = null; pendingRelocate = null; relocFails = 0; relocGiveUp.clear()
                sellFails = 0; counter = null
                battleAct = null; battleFails = 0; battleBad = null; battleShop = null; battleMiss = 0; pendingItem = null; itemFrames = 0
            }
            if (deployFrames == 0 && !foeStep(bmp, nowMatch)) battleStep(bmp)
            return
        }
        controller.transition(AgentState.ANALYZING)
        if (!wasDeploy) { deploySince = nowMatch; battleAct = null; boughtRound = false; flying = null; dummyTries = 0; tile = null; tileVotes = 0; tileLooks = 0; tileDone = 0; swappedIn.clear(); swapMiss = 0; echoSwaps = 0; trick = kotlin.random.Random.nextFloat() < Formation.TRICK; tricks = 0; starTries = 0; cover = false; if (roundNo <= 1) heldRound = 0; itemFails = 0; foeId = null; foeStart = 0L; foeCount = 0; hold = false; holdAt = 0L; check.newRound(); brain.bold = 1f; mergesAtStart = mergesDone; movedTo.clear(); against = null; aimed = null; strangeTries.clear(); softFails = 0; votes.clear(); agreed.clear(); foeVotes.clear(); foeUnits.clear(); doubted.clear(); doubtAt.clear() }
        // Номер раунда написан на экране. Меньше прежнего — это уже другой матч. Ему верим, только если число держится полсекунды.
        val onScreen = if (deployFrames > 0) DigitReader.round(bmp) else null
        if (onScreen != roundSeen) { roundSeen = onScreen ?: roundSeen; roundSeenAt = nowMatch }
        if (onScreen != null && onScreen != roundNo && (roundNo == 0 || onScreen > roundNo || nowMatch - roundSeenAt > 500)) {
            if (onScreen < roundNo) { log("Начался новый матч"); forgetMatch(); deploySince = nowMatch }
            roundNo = onScreen; lastRoundAt = nowMatch; foreignRemoved = 0
            if (glowBench && mod != com.mergetacticsai.strategy.Mod.ECHO_BENCH) held[4] = null
            journal?.setRound(roundNo); runCatching { onRound(roundNo) }
        } else if (onScreen == null && !wasDeploy && (roundNo == 0 || System.currentTimeMillis() - lastRoundAt > 15000)) {
            roundNo++; lastRoundAt = System.currentTimeMillis(); foreignRemoved = 0
            if (glowBench && mod != com.mergetacticsai.strategy.Mod.ECHO_BENCH) held[4] = null
            journal?.setRound(roundNo); runCatching { onRound(roundNo) }
        }
        wasDeploy = true
        onTrainingFrame(bmp)
        if (!perms().canControlGame) return

        val now = System.currentTimeMillis()
        val bench = benchNow(bmp, now)
        if (!glowBench && ScreenState.glowSlot(bmp, 4)) { glowBench = true; log("Крайний слот скамейки подсвечен модификатором") }
        trackBench(bmp, bench, now)
        occupiedCells(bmp)
        lookAround(bmp, bench, knowledge(), now)
        if (building == 0 && mod == com.mergetacticsai.strategy.Mod.BUILD_TRAINING && roundNo <= 2 && mergesDone < 3) prizeSlots.firstOrNull { bench[it] }?.let { building = 100 + it; log("Здание из сферы — в слоте ${it + 1}") }
        if (tileVotes < 3 && now - tileLookAt > 200 && tileLooks < 40 && (mod == com.mergetacticsai.strategy.Mod.NONE && modLogged || tileKind() > 0 || mod == com.mergetacticsai.strategy.Mod.CURSED_TILE)) {
            tileLookAt = now; tileLooks++
            val t = com.mergetacticsai.vision.ModEye.tile(bmp) { occupiedCells(bmp)[it] }
            if (t != null && t == tile) { if (++tileVotes == 3) log("Особая клетка: ряд ${HexGrid.cells[t].row - HexGrid.FIRST_ROW + 1}, клетка ${HexGrid.cells[t].col + 1}") } else { tile = t; tileVotes = 0 }
        }
        if (prizeWait(now)) return
        val sigs = LongArray(3) { PixelOps.cardSignature(bmp, it) }
        val afford = BooleanArray(3) { PixelOps.cardAffordable(bmp, it) && blockedCard?.let { b -> close(b, sigs[it]) } != true }
        val arrow = BooleanArray(3) { PixelOps.cardMergeArrow(bmp, it) }

        if (now - lastDebug > 5000) {
            lastDebug = now
            val e = elixirNow(bmp, now)
            log("Вижу: эликсир=${e ?: "?"}, доступно=${afford.joinToString("") { if (it) "✓" else "✗" }}, стрелки=${arrow.joinToString("") { if (it) "↑" else "·" }}, скамейка=${bench.count { it }}/5, поле=${counter?.let { "${it.first}/${it.second}" } ?: "?"}")
        }

        // Проверка покупки: картинка карточки должна измениться.
        // Продажа с полным кошельком подтверждается, пока идёт следующая покупка: новая карточка вот-вот сядет в этот же слот.
        pendingSell?.let { if (!bench[it.slot]) soldBench(it) }
        // Проверка покупки: после неё магазин сразу прячет все карточки и показывает новые.
        val shopReady = ScreenState.shopReady(bmp)
        pendingBuy?.let { p ->
            val passed = if (p.ids == null) java.lang.Long.bitCount(p.sig xor sigs[p.index]) > CardMemory.MAX_DIST else shopReady && shopIds(bmp, knowledge())?.let { it != p.ids } == true
            if (p.combo && !passed && now - p.at < 1100) { if (!shopReady || now - p.at < 700) return }
            if (if (p.combo) passed else !shopReady || passed) {
                if (p.combo) comboBad = 0
                if (p.ids != null) onTime()
                if (!boughtRound && !p.arrow && p.troopId != null && held.none { it?.troopId == p.troopId } && board.values.none { it.troopId == p.troopId }) { firstBuy = p; firstVotes = 0 } else if (firstBuy?.troopId == p.troopId) firstBuy = null
                boughtRound = true
                memory.recordBuy(p.sig); onBought(p); recentBuy = PendingBuy(p.index, p.sig, p.cost, p.trait, p.troopId, System.currentTimeMillis(), arrow = p.arrow); flying = recentBuy
                journal?.outcome(p.jid, true, "магазин обновился — покупка прошла")
                buyFails = 0; pendingBuy = null; blockedCard = null; check.act("купить", p.index, true)
                if (p.arrow) mergesDone++
                p.cost?.let { cst -> elixirCache?.let { (e, t) -> elixirCache = (e - cst).coerceAtLeast(0) to t } }
            } else if (p.combo) {
                pendingBuy = null; if (++comboBad == 3) log("Продажа вместе с покупкой не проходит — до конца катки делаю по очереди"); tooEarly()
            } else if ((p.early || p.ids != null && buyGap < 750f) && now - p.at > 420) { pendingBuy = null; tooEarly()
            } else if (now - p.at > Timing.verifyDelayMs) {
                journal?.outcome(p.jid, false, "магазин не обновился за ${Timing.verifyDelayMs} мс — покупка не подтверждена")
                buyFails++; lastTried = p.sig; pendingBuy = null; check.act("купить", p.index, false)
            } else return
        }
        if (buyFails >= 3) {
            // Останавливаться нельзя: раунд короткий. Пропускаем эту карточку, пока магазин не сменится.
            log("Покупка не проходит три раза подряд — пробую другую карточку")
            blockedCard = lastTried; buyFails = 0; delay(500); return
        }
        // Проверка выставления: слот скамейки должен опустеть. Неудача — пауза 20 секунд.
        pendingPlace?.let { p ->
            if (!bench[p.slot]) { check.act("выставить", p.cell, true); placeGate.onSuccess(); p.unit?.let { board[p.cell] = it }; pendingPlace = null }
            // Место на глазах заняла купленная карточка: это не ошибка, пробуем позже.
            else if (p.soft && now - p.at > 450) { placedAt.remove(p.cell); pendingPlace = null; roomSince = 0L; softFails++ }
            else if (now - p.at > 700) {
                check.act("выставить", p.cell, false); badCells += p.cell; placedAt.remove(p.cell); pendingPlace = null; placeGate.onFail(); boardFullHint = true
                log("Не получилось поставить на поле — следующая попытка через 20 с")
            } else return
        }
        // Проверка обмена: глаза должны увидеть на клетке того, кого мы туда тащили.
        pendingSwap?.let { p ->
            val v = votes[p.cell]?.takeIf { it.n >= 2 && it.at > p.at }?.id
            if (now - p.at < SWAP_MS || (v == null && now - p.at < 1100 && knowledge().eyes != null)) return
            pendingSwap = null
            if (v != null && v == p.out?.troopId && v != p.inn.troopId) {
                board[p.cell] = p.out; held[p.slot] = heldFor(p.inn, knowledge()); swapMiss++
                check.act("поменять", p.cell, false); log("Поменять местами не вышло (попытка $swapMiss из 2)")
            } else { swapMiss = 0; check.act("поменять", p.cell, true) }
        }
        // Проверка продажи.
        pendingSell?.let { p ->
            if (!bench[p.slot]) soldBench(p)
            // Жест закончен, а денег хватает и так: на записи 0.22.0 ожидание картинки съедало по 0,3 с на каждой второй покупке, и к бою оставалось 20 лишних капель.
            else if (p.rich && now - p.at in 170..900) bench[p.slot] = false
            // Слот уже заняла новая карточка: продажа прошла, просто пустым его на кадрах не застали.
            else if ((recentBuy?.at ?: 0L) > p.at) { journal?.outcome(p.jid, true, "после продажи прошла следующая покупка"); pendingSell = null }
            else if (now - p.at > 900) {
                journal?.outcome(p.jid, false, "слот не опустел за 0,9 с — продажа не подтверждена"); sellFails++; purse.reset(); pendingSell = null; check.act("продать со скамейки", p.slot, false)
                // Незнакомец не продаётся со второго раза — это чучело.
                if (++slotSellFails[p.slot] >= 2 && held[p.slot]?.troopId == null) { fixedSlots += p.slot; sellFails = 0; log("Слот ${p.slot + 1} не продаётся — похоже, чучело. Больше не трогаю") }
            }
            else return
        }
        // Проверка продажи с поля: полоска над клеткой должна исчезнуть.
        pendingFieldSell?.let { p ->
            if (!occupiedCells(bmp)[p.cell]) {
                journal?.outcome(p.jid, true, "клетка опустела — продано")
                traded(board[p.cell]?.stars ?: 1, board[p.cell]?.troopId); board.remove(p.cell); placedAt.remove(p.cell); equipped.remove(p.cell); missingSince.remove(p.cell); fieldSellFails.remove(p.cell); pendingFieldSell = null
                elixirCache = null; swapFails = 0; boardFullHint = false; placeGate.reset(); counter = null; counterAt = 0L
                check.act("продать с поля", p.cell, true); log("Продано с поля: «${p.name}»")
            } else if (now - p.at > 1100) {
                val n = (fieldSellFails[p.cell] ?: 0) + 1
                fieldSellFails[p.cell] = n; purse.reset(); pendingFieldSell = null; check.act("продать с поля", p.cell, false)
                journal?.outcome(p.jid, false, "войско осталось на клетке")
                log("«${p.name}» с поля не продалось (попытка $n из 3)")
                if (n >= 2 && board[p.cell] == null) { fixed += p.cell; log("Не продаётся — похоже, чучело. Больше не трогаю") }
            } else return
        }
        // Проверка переноса лишнего с поля на скамейку: клетка пуста, слот скамейки занят.
        pendingBoardMove?.let { p ->
            val moved = !occupiedCells(bmp)[p.cell] && bench[p.slot]
            if (moved) {
                board.remove(p.cell); if (p.unit.troopId == com.mergetacticsai.vision.UnitEyes.DUMMY) { fixed.remove(p.cell); fixedSlots += p.slot; dummyRound = roundNo; dummySlot = p.slot }; votes.remove(p.cell); votes.remove(100 + p.slot); ghost[p.slot] = null; pendingBoardMove = null; swapFails = 0; boardFullHint = false
                placeGate.reset(); counter = null; counterAt = 0L; ignoreFullUntil = now + 2500; lastSwapAt = now
                held[p.slot] = if (p.unit.troopId == com.mergetacticsai.vision.UnitEyes.DUMMY) null else heldFor(p.unit, knowledge())
                log("Убрал «${unitName(knowledge(), p.unit)}» с поля на скамейку — место свободно")
            } else if (now - p.at > 1500) {
                swapFails++; pendingBoardMove = null; if (p.dagger) { equipped[p.cell] = p.unit.troopId; worn[ItemBook.DAGGER] = p.unit.troopId }
                log("Не удалось перенести войско с поля на скамейку (попытка $swapFails из 3)")
            } else return
        }
        // Проверка перестановки по карте: старая клетка пуста, новая занята.
        pendingRelocate?.let { p ->
            val gone = !occupiedCells(bmp)[p.from]
            val there = occupiedCells(bmp)[p.to]
            if (gone && there) {
                board.remove(p.from); board[p.to] = p.unit; if (fixed.remove(p.from)) fixed += p.to; equipped.remove(p.from)?.let { equipped[p.to] = it }; pendingRelocate = null; relocFails = 0; check.act("переставить", p.from, true)
                log("Войско теперь на клетке ${HexMap.label(HexGrid.cells[p.to].toHex())}")
            } else if (now - p.at > 1200) {
                relocGiveUp += p.from to p.to; relocFails++; check.act("переставить", p.from, false); pendingRelocate = null
                log("Не удалось переставить войско (попытка $relocFails из 3)")
            } else return
        }

        // Счётчик N/M только что пропал: бой начался, поле уже не трогаем.
        if (deployFrames == 0) return
        val (w, h) = screen()
        val k = knowledge()
        val build = currentBuild(k)
        lookAtRival(bmp, k, now)
        // Пока карточки вылетают, вместо них виден фон: не распознаём и не нажимаем.
        if (!shopReady) {
            shopSeen = null
            if (!quickPut(bmp, bench, k, build, now, w, h)) quickSell(k, build, bmp, bench, now, w, h)
            return
        }
        val calm = shopSeen?.let { (0..2).all { i -> close(it[i], sigs[i]) } } == true
        shopSeen = sigs
        // Раньше нажатие пропадёт: игра ещё убирает старые карточки.
        if (newBrain() && now - lastBuyTapAt < earlyMs) return
        val ids = if (newBrain()) shopIds(bmp, k) else null
        if (!calm && ids == null) return
        if (calm && ids != null) for (i in 0..2) if (arrow[i] || afford[i]) calmSig[ids[i]] = sigs[i]
        if (ids != null && ids == boughtIds && now - (recentBuy?.at ?: 0L) < 900) return
        // Сразу после покупки на миг снова видны старые карточки.
        if (now - (recentBuy?.at ?: 0L) < 900 && boughtShop?.let { (0..2).all { i -> close(it[i], sigs[i]) } } == true) return
        val stars = ScreenState.benchStars(bmp)
        for (i in 0 until 5) if (!bench[i]) { if (ScreenState.slotEmpty(bmp, i)) benchMem[i] = 0 } else if (stars[i] > 0) benchMem[i] = stars[i]
        val twoStar = BooleanArray(5) { stars[it] >= 2 || (stars[it] == 0 && PixelOps.benchTwoStar(bmp, it)) }
        // Белый счётчик — на поле есть место, серый — поле заполнено.
        val boardFull = !ScreenState.hasRoom(bmp)
        val benchUnits: List<BenchUnit?> = (0 until 5).map { i ->
            if (!bench[i]) null else BenchUnit(i, held[i]?.sig, held[i]?.cost, held[i]?.trait, held[i]?.troopId, twoStar[i])
        }

        // Карточки магазина: цена, свойство (из «Обучения» или по значку), допуск по выбору пользователя.
        val cards = (0..2).map { i ->
            val mystery = i == 2 && mod == com.mergetacticsai.strategy.Mod.MYSTERY_SHOP
            val troop = if (mystery) null else ids?.let { k.troops[it[i]] } ?: k.known.lookup(sigs[i])?.let { k.troops[it] } ?: matchTroop(k, sigs[i], bmp, i)
            if (troop == null && calm && !mystery && sigs[i] !in loggedUnknown) {
                loggedUnknown += sigs[i]
                onUnknownCard(sigs[i], PixelOps.cardCrop(bmp, i))
            }
            val trait = troop?.trait?.takeIf { it.isNotEmpty() } ?: TraitIcons.classify(bmp, i)
            var cost = if (mystery) 3 else troop?.cost ?: costs.get(sigs[i])
            val tries = costTries[sigs[i]]
            val nowCost = System.currentTimeMillis()
            if (cost == null && afford[i] && (tries == null || (tries.first < 3 && nowCost - tries.second > 1000))) {
                costTries[sigs[i]] = ((tries?.first ?: 0) + 1) to nowCost
                cost = ocr.readCost(bmp, i)?.also { costs.put(sigs[i], it) }
            }
            val pol = k.policy
            val allowed = when {
                !pol.strict || arrow[i] -> true
                pol.traits.isNotEmpty() && trait != null -> (trait in pol.traits || troop?.trait2 in pol.traits) && (troop == null || troop.id in pol.enabled)
                else -> pol.allows(troop, false)
            }
            // Выбрана «сборка на 7 карт» — покупаем только её войск. Неопознанные карточки не берём: так эликсир не уходит на лишних.
            val inPick = k.placeSel.isEmpty() || (troop != null && troop.id in k.placeSel)
            val filler = troop != null && bench.any { !it }
            ShopCard(i, if (calm) sigs[i] else troop?.id?.let { calmSig[it] } ?: sigs[i], cost, trait, troop?.id, if (calm) afford[i] else true, arrow[i], arrow[i] || filler || (allowed && inPick))
        }

        // 0) Две одинаковые 1★ на скамейке не слились за 4 секунды — тянем один на другого.
        val seenPairs = HashSet<Pair<Int, Int>>()
        for (i in 0 until 5) for (j in i + 1 until 5) {
            val si = held[i]?.sig; val sj = held[j]?.sig
            if (!bench[i] || !bench[j] || si == null || sj == null || !close(si, sj) || twoStar[i] || twoStar[j]) continue
            val key = i to j
            seenPairs += key
            val since = pairSince.getOrPut(key) { now }
            if (now - since > 4000 && (mergeTries[key] ?: 0) < 2) {
                mergeTries[key] = (mergeTries[key] ?: 0) + 1
                val ok = act {
                    GestureController.drag(ScreenRegions.benchX[i] * w, ScreenRegions.BENCH_Y * h,
                        ScreenRegions.benchX[j] * w, ScreenRegions.BENCH_Y * h, 400)
                }
                if (ok) log("Слияние не произошло само — сливаю слоты ${i + 1} и ${j + 1}")
                pairSince[key] = now
                delay(Timing.mergeDelayMs); return
            }
        }
        pairSince.keys.retainAll(seenPairs)

        // Незнакомое войско (стартовое, чучело, подарок) — посмотреть, кто это.
        if (knowOwn(bmp, bench, k, ScreenState.timeLeft(bmp) * phaseSecs(roundNo), now)) return

        // Первый раунд начинаем с вопроса «кто стоит на поле»: от этого зависит, какие карточки — пары.
        if (newBrain() && roundNo == 1 && ownedSigs.isEmpty() && strangeTries.isEmpty() && now - deploySince < 1500 && occupiedCells(bmp).withIndex().any { (ix, o) -> o && ix !in board }) return
        if (newBrain()) { brainStep(bmp, now, k, build, bench, stars, cards, LongArray(3) { cards[it].sig }, boardFull, ScreenState.timeLeft(bmp) * phaseSecs(roundNo), w, h, ids, !calm); return }

        // 1) Выставляем со скамейки на поле по сетке: только на свободные клетки, не чаще раза в 20 с после неудачи.
        val left = ScreenState.timeLeft(bmp) * phaseSecs(roundNo)
        // Круг слияний: раунды 1–5 и начало 6-го, пока не набрано 45. Последние секунды — на расстановку лучших.
        val circle = mergesDone < SpinPlanner.MERGE_GOAL && (roundNo in 1..5 || roundNo == 6 && left > 20f)
        val spin = circle && left > (if (roundNo >= 4) 5.5f else 4.5f)
        val swap = if (circle && (!spin || bench.all { it })) lineUp(k, bmp, benchUnits, stars, build, boardFull) else null
        val slot = if (circle) swap?.bench
            else CycleStrategy.pickPlacement(benchUnits, build, k.placeSel)
        if (circle && !spin && boardFull && left > 2f) swap?.victim?.let { v ->
            if (sellFromField(v, board[v]?.let { unitName(k, it) } ?: "незнакомое войско", "перед боем меняю на войско сильнее", w, h)) return
        }
        if (left > 1f && (if (circle) !spin && (swap == null || left < 3f) else left < 12f || bench.none { it }) && handleItem(k, bmp, build, w, h)) return
        val wanted = slot?.let { benchUnits[it] }
        val wantedInBuild = wanted != null && CycleStrategy.inBuild(wanted.trait, wanted.troopId, build)
        // Боец сборки ждёт на скамейке, а поле полное — заменяем: лишнего продаём прямо с поля, затем ставим бойца сборки.
        if (!circle && slot != null && wanted != null && wantedInBuild && now >= ignoreFullUntil) {
            val full = boardFull
            if (full && trySwap(k, build, wanted, bench, bmp, w, h, now, cards.filter { it.arrow }.mapNotNull { it.troopId }.toSet())) { delay(200); return }
        }
        if ((!spin || bench.all { it }) && slot != null && !boardFull && placeGate.canTry()) {
            run {
                val occupied = occupiedCells(bmp)
                syncBoard(occupied)
                val bu = benchUnits[slot]
                val tid = bu?.let { idOf(it.troopId, it.trait) }
                val unit = if (bu != null && tid != null) PlacedUnit(tid, if (bu.twoStar) 2 else 1) else null
                val ownBoard: Map<HexCell, PlacedUnit> = board.entries.associate { HexGrid.cells[it.key].toHex() to it.value }
                val target = PositionEngine.pickGridCell(unit, occupied, badCells, ownBoard, positionNow(!circle))
                if (target == null) {
                    placeGate.onFail()
                    log("Нет свободных клеток на поле — следующая попытка через 20 с")
                } else {
                    val ix = HexGrid.indexOf(target)
                    val ok = act { GestureController.drag(ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, target.x * w, target.y * h) }
                    if (ok) {
                        log("Выставляю на поле (ряд ${target.row - HexGrid.FIRST_ROW + 1}, клетка ${target.col + 1})" + if (twoStar[slot]) " 2★" else "")
                        pendingPlace = PendingPlace(slot, ix, System.currentTimeMillis(), unit)
                    }
                    delay(Timing.placeDelayMs); return
                }
            }
        }

        // 1б) Боец сборки стоит не на своей клетке по карте — переставляем на свободную клетку по плану.
        val planNow = positionNow().plan
        if (!circle && planNow.isNotEmpty() && pendingRelocate == null && pendingBoardMove == null &&
            relocFails < 3 && now - lastRelocAt > 2500
        ) {
            val occ = occupiedCells(bmp)
            syncBoard(occ)
            val rel = FieldFixer.pickRelocation(board, occ, planNow, badCells, relocGiveUp)
            if (rel != null) {
                lastRelocAt = now
                val from = HexGrid.cells[rel.fromIx]; val to = HexGrid.cells[rel.toIx]
                val ok = act { GestureController.drag(from.x * w, from.y * h, to.x * w, to.y * h, 450) }
                if (ok) {
                    log("«${unitName(k, rel.unit)}» стоит не по карте — переставляю на ${HexMap.label(to.toHex())}")
                    pendingRelocate = PendingRelocate(rel.fromIx, rel.toIx, now, rel.unit)
                }
                delay(200); return
            }
        }

        if (left > 1f && (if (circle) !spin && swap == null else left < 9f && positionNow().plan.isEmpty()) && arrange(k, bmp, w, h)) return

        // 1в) Тактическая перестановка: только в фазе расстановки, при полном наборе
        // проверенных вручную данных и заметном выигрыше модели. Не меняем бойца из карты сборки.
        if (!circle && tacticalMoveRound != roundNo && pendingRelocate == null && pendingBoardMove == null) {
            val occ = occupiedCells(bmp)
            syncBoard(occ)
            val ownLayout = board.entries.associate { HexGrid.cells[it.key].toHex() to it.value }
            val freeCells = HexGrid.cells.filterIndexed { ix, cell -> !occ[ix] && ix !in badCells }.map { it.toHex() }
            tacticalMoveRound = roundNo
            val posCtx = positionNow()
            val move = PositionEngine.bestTacticalMove(ownLayout, freeCells, posCtx)
            if (move != null && move.inputConfidence >= 0.75f) {
                val fromIx = HexGrid.cells.indexOfFirst { it.toHex() == move.from }
                val toIx = HexGrid.cells.indexOfFirst { it.toHex() == move.to }
                if (fromIx >= 0 && toIx >= 0 && occ[fromIx] && !occ[toIx]) {
                    val from = HexGrid.cells[fromIx]; val to = HexGrid.cells[toIx]
                    val ok = act { GestureController.holdDrag(from.x * w, from.y * h, to.x * w, to.y * h, Timing.holdMs, Timing.dragMs, Timing.dwellMs) }
                    if (ok) {
                        tacticalMoveRound = roundNo
                        log("Тактическая перестановка: ${unitName(k, move.unit)} ${HexMap.label(move.from)} → ${HexMap.label(move.to)}; оценка ${"%.3f".format(move.scoreBefore)} → ${"%.3f".format(move.scoreAfter)}, уверенность входных данных ${"%.0f".format(move.inputConfidence * 100)}%. Оценка боя приблизительная")
                        pendingRelocate = PendingRelocate(fromIx, toIx, now, move.unit)
                    }
                    delay(200); return
                }
            }
        }

        // 2) Прокрутка: слияние → войско сборки → дешёвая карточка; лишние продаются, когда мешают или нужен эликсир.
        val op = oddsParams()
        val env = Env(
            elixir = elixirNow(bmp, now), income = op.income,
            roundsLeft = (op.rounds - roundNo + 1).coerceAtLeast(1),
            shopSlots = op.shopSlots, tiers = tiersOf(k.troops.values.toList()), weights = op.weights,
        )
        val lines = buildLines(k, bench, twoStar)
        val buildNow = currentBuild(k)
        ownCopies = lines.mapNotNull { l -> l.troopId?.let { it to (l.ones + 2 * l.twos) } }.toMap()
        ownBoard = board.values.filter { !FieldFixer.isPseudo(it.troopId) }.map { Seen(it.troopId, it.stars) }
        // Оценка прокачки: звёздность, копии, пул, шанс, цена и сила улучшения по каждому войску.
        if (lines.isNotEmpty() && now - lastEvalAt > 15000) {
            lastEvalAt = now
            val posCtx = positionNow()
            val boardLayout: Map<HexCell, PlacedUnit> = board.entries.associate { HexGrid.cells[it.key].toHex() to it.value }
            val uctx = UpgradeContext(
                lines = lines, build = buildNow,
                traitTiers = k.traits.associate { it.id to it.tiers },
                names = { id -> k.traits.firstOrNull { it.id == id }?.name ?: id },
                ruler = posCtx.combat.ruler, modifiers = posCtx.combat.modifiers,
                matchup = if (posCtx.enemy.isNotEmpty()) MatchupInput(boardLayout + posCtx.enemy, posCtx.stats, posCtx.combat) else null,
            )
            val top = ContextEvaluator.rank(uctx, env, UpgradeRules.from(op)) { l -> l.troopId?.let { k.troops[it]?.name } ?: "войско" }.take(3)
            log("Оценка прокачки: " + top.joinToString(" | ") { ContextEvaluator.describe(it) })
            journal?.log("EVAL", "Оценка прокачки", "Плановая оценка войск: звёздность, копии, пул, шанс, цена, сила и контекст.",
                top.joinToString("\n") { ContextEvaluator.describe(it) }, "INFO", dedupKey = "eval")
        }
        val arrowIds = cards.filter { it.arrow }.map { it.troopId ?: repKey(it.sig) }.toSet()
        val occNow = occupiedCells(bmp)
        syncBoard(occNow)
        checkHold(occNow, boardFull, now)
        val save = saveField(left)
        val fieldUnits = board.filter { (ix, _) -> occNow[ix] && ix !in fixed && (fieldSellFails[ix] ?: 0) < 3 }.map { (ix, u) ->
            val t = k.troops[u.troopId]
            SpinUnit(ix, u.troopId, t?.cost ?: 3, u.stars, CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, buildNow), u.stars == 1 && u.troopId in arrowIds, keepItem(ix) || keepGoblin(u.troopId, u.stars, left, k) || keepBuild(u.stars, CycleStrategy.inBuild(fieldTrait(u, k), u.troopId, buildNow)), !keepItem(ix) && (u.stars == 1 || left > 12f))
        } + strangers(occNow, unexplained(arrowIds)).map { ix -> SpinUnit(ix, null, 2, fieldNow[HexGrid.cells[ix].toHex()] ?: 1, false) }
        val spinCards = cards.map { SpinCard(it.index, it.troopId ?: repKey(it.sig), it.cost ?: 3, it.affordable, it.arrow, CycleStrategy.inBuild(it.trait, it.troopId, buildNow), prefer(it.troopId, k)) }
        val spinBench = benchUnits.map { u -> u?.let {
                val key = benchKey(it.slot)
                SpinUnit(it.slot, key, it.cost ?: 3, stars[it.slot].coerceAtLeast(if (it.twoStar) 2 else 1),
                    CycleStrategy.inBuild(it.trait, it.troopId, buildNow), !it.twoStar && key in arrowIds, keepSlot(it.slot) || keepGoblin(it.troopId, if (it.twoStar) 2 else 1, left, k) || keepBuild(stars[it.slot], CycleStrategy.inBuild(it.trait, it.troopId, buildNow)), it.slot !in fixedSlots && (!it.twoStar || left > 12f))
            } }
        val move = when {
            spin -> SpinPlanner.cycle(spinCards, spinBench, fieldUnits, env.elixir, !boardFull && !bench.all { it }, save, roundNo >= 4) ?: SpinAction.Wait("круг: крутить больше нечем")
            // Поле перед боем уже не трогаем, докупаем на то, что лежит на скамейке.
            circle -> (if (left > 1.5f) SpinPlanner.cycle(spinCards, spinBench, emptyList(), env.elixir, !boardFull) else null) ?: SpinAction.Wait("поле готово к бою")
            else -> SpinPlanner.decide(spinCards, spinBench, ownCopies, env.elixir, if (hold) emptyList() else fieldUnits, ScreenState.timeLeft(bmp) < 0.15f)
        }
        planDetails = "Эликсир: ${env.elixir ?: "не прочитан"}\nСборка: " + buildNow.troops.joinToString { k.troops[it]?.name ?: it }
        planReason = move.reason
        // Для разбора записи: что бот видел в момент решения.
        val seen = "ВИЖУ р$roundNo здоровье=$ownHp соперник=${foeId ?: "?"}${if (hold) " держу" else ""} слияний=$mergesDone${if (spin) " круг" else ""} эликсир=${env.elixir ?: "?"} время=${"%.2f".format(ScreenState.timeLeft(bmp))} поле=${if (boardFull) "полное" else "есть место"} | магазин: " +
            cards.joinToString(", ") { "${it.troopId ?: "?"}${it.cost ?: ""}${if (it.affordable) "+" else "-"}${if (it.arrow) "↑" else ""}" } +
            " | скамейка: " + (0 until 5).joinToString(", ") { i -> if (!bench[i]) "·" else (held[i]?.troopId ?: "?") + "*".repeat(stars[i]) } +
            " | поле: " + occNow.indices.filter { occNow[it] }.joinToString(", ") { ix -> "${HexMap.label(HexGrid.cells[ix].toHex())}=${board[ix]?.troopId ?: "?"}" + "*".repeat(fieldNow[HexGrid.cells[ix].toHex()] ?: 0) } +
            " | сборка: " + buildNow.troops.joinToString(",") + " → " + move
        if (seen != lastSeen) { lastSeen = seen; com.mergetacticsai.record.ScreenRecorder.note(seen) }
        val pick = when (move) {
            is SpinAction.Wait -> {
                if (move.reason != lastPlan || now - lastPlanAt > 10000) { lastPlan = move.reason; lastPlanAt = now; log("Прокрутка: ${move.reason}") }
                return
            }
            is SpinAction.Sell -> {
                sellBench(move.slot, move.reason, k, w, h); return
            }
            is SpinAction.SellField -> {
                sellFromField(move.cell, board[move.cell]?.let { unitName(k, it) } ?: "незнакомое войско", move.reason, w, h); return
            }
            is SpinAction.Buy -> move.index
        }
        buyCard(pick, cards, sigs, k, w, h)
    }

    private fun soldBench(p: PendingSell) {
        journal?.outcome(p.jid, true, "слот скамейки опустел — продано")
        traded(benchMem[p.slot], held[p.slot]?.troopId)
        sellFails = 0; pendingSell = null; elixirCache = null; check.act("продать со скамейки", p.slot, true); log("Продан лишний юнит")
        val hs = p.held?.sig
        if (hs != null && held.none { it?.sig != null && close(it.sig, hs) }) ownedSigs.removeAll { close(it.first, hs) }
        // Продали ту самую карточку, что считалась «летящей»: больше её нигде нет.
        if (p.held?.troopId != null && flying?.troopId == p.held.troopId) flying = null
    }

    /** Продать со скамейки: перетаскиваем в зону продажи. Неудача — в следующий раз медленнее. */
    private suspend fun sellBench(slot: Int, reason: String, k: LoopKnowledge, w: Int, h: Int, rich: Boolean = false) {
        if (sellFails >= 3) { sellFails = 0; delay(1500); return }
        val ok = act { GestureController.drag(ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, ScreenRegions.SELL_X * w, ScreenRegions.SELL_Y * h, if (sellFails > 0) 300 else FAST_DRAG) }
        if (ok) {
            val name = held[slot]?.troopId?.let { k.troops[it]?.name } ?: "войско"
            log("Продаю «$name» (слот ${slot + 1}): $reason")
            val jid = journal?.log("SELL", "Продажа: «$name», слот ${slot + 1}", reason, planDetails, "PLANNED") ?: -1L
            pendingSell = PendingSell(slot, System.currentTimeMillis(), held[slot], jid, rich && sellFails == 0)
        }
        delay(Timing.sellDelayMs)
    }

    /** Разбор собственных ошибок за катку. */
    private val check = SelfCheck()
    /** Решения, которые после катки разбираем на симуляторе. */
    private val regrets = com.mergetacticsai.strategy.Regrets()
    private fun hhmmss() = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())

    /** Перед боем: что выставили мы, что соперник и чего ждёт симулятор. */
    private fun noteFight(bmp: Bitmap) {
        val own = board.entries.sortedBy { it.key }.joinToString(",") { (ix, u) -> "${u.troopId}${u.stars}.${ix / HexGrid.COLS}${ix % HexGrid.COLS}" }
        val foe = FoeBook.known(foeUnits.values.toList())
        val blind = foeUnits.values.count { it.id == UNKNOWN }
        if (board.isNotEmpty()) regrets.fight(roundNo, board.filterKeys { it !in dummyCells }.map { (ix, u) -> FightUnit(u.troopId, u.stars, ix) }, (0 until 5).mapNotNull { i -> held[i]?.troopId?.let { FightUnit(it, benchMem[i].coerceIn(1, 4), 0) } }, foeUnits.values.filter { it.id != com.mergetacticsai.vision.UnitEyes.DUMMY }, FoeBook.cap(roundNo), hhmmss())
        // По неполному составу прогноз врёт: на записи 0.18.0 бот дважды обещал 100 %, а с настоящими войсками соперника тот же симулятор даёт 1 % и 46 %.
        val c = if (foe.isEmpty() || board.isEmpty() || blind > 0) null else fight.chance(FoeBook.team(board.map { (ix, u) -> FightUnit(u.troopId, u.stars, ix) }).also { it.gift = gift; if (tileKind() > 0 && tileVotes >= 3) { it.tiled = board.keys.indexOf(tile); it.tile = tileKind() } }, FoeBook.team(foe), 60)
        check.battle(roundNo, ownHp, DigitReader.elixir(bmp) ?: 0, c, own, foeUnits.values.joinToString(",") { "${it.id}${it.stars}.${it.cell / HexGrid.COLS}${it.cell % HexGrid.COLS}" })
        if (newBrain() && board.isNotEmpty()) log("В бой: " + board.values.sortedByDescending { it.stars }.joinToString { "${unitName(knowledge(), it)} ${it.stars}★" })
        if (c != null) log("Прогноз боя: ${(c * 100).toInt()}% на победу")
        else if (blind > 0) log("Не узнал войск соперника: $blind из ${foeUnits.size} — прогноз не считаю")
    }

    private fun noteResult(hp: Int) { check.result(hp)?.let { com.mergetacticsai.record.ScreenRecorder.note(it); regrets.result(check.lastLost) } }

    private fun reportMatch() { check.report().let { r -> if (r.isNotEmpty()) { log("Разбор катки:"); r.forEach { log("• $it") } } }; check.clear()
        val k = knowledge()
        runCatching { regrets.top(3) }.getOrDefault(emptyList()).let { l -> if (l.isNotEmpty()) { log("Самые дорогие решения катки (оценка симулятора):"); l.forEachIndexed { i, c -> log("ДОРОГО ${i + 1}) " + c.text { id -> k.troops[id]?.name ?: id }) } } }
        regrets.clear()
    }

    // ---- новый стратег

    private val brain = Brain()
    private val hand = Hand()
    private var mergesAtStart = 0
    /** Чему соответствует войско в [hand]: клетка поля или 100 + слот скамейки. */
    private val handRef = IntArray(Hand.MAX)
    private val commoner = com.mergetacticsai.map.S12.index.getValue("knight")
    private fun s12(id: String?) = id?.let { com.mergetacticsai.map.S12.index[it] }

    /** Переносит увиденное на экране в [hand]. */
    private fun fillHand(occ: List<Boolean>, bench: BooleanArray, stars: (Int) -> Int, shop: List<String?>, elixir: Int, full: Boolean, left: Float, battle: Boolean, build: Build, k: LoopKnowledge, arrows: List<Boolean> = NO_ARROWS) {
        val h = hand; h.n = 0; val t = System.currentTimeMillis()
        // Поле было полным, и войско отскочило обратно на скамейку: на клетке его нет. На записи 0.19.0 Золотой рыцарь был «и там и там», и ради второго бот продал Лучницу.
        if (!battle) for (ix in placedAt.keys.toList()) if (!occ[ix] && t - placedAt.getValue(ix) > 250) placedFrom[ix]?.let { sl -> if (bench[sl] && ix in board && held[sl]?.troopId == board[ix]?.troopId) { placedAt.remove(ix); board.remove(ix) } }
        for (ix in occ.indices) if (occ[ix] || (ix in board && (battle || justPlaced(ix)))) {
            if (ix in dummyCells) continue
            val u = board[ix]; if (h.n >= Hand.MAX) break
            handRef[h.n] = ix
            h.add(s12(u?.troopId) ?: commoner, (u?.stars ?: fieldNow[HexGrid.cells[ix].toHex()] ?: 1).coerceIn(1, 4), true, ix in fixed || (fieldSellFails[ix] ?: 0) >= 3 || (u == null && ((fieldNow[HexGrid.cells[ix].toHex()] ?: 1) >= 3 || mod == com.mergetacticsai.strategy.Mod.BUILD_TRAINING)))
        }
        for (i in 0 until 5) if (bench[i] && h.n < Hand.MAX) { handRef[h.n] = 100 + i; h.add(s12(held[i]?.troopId) ?: commoner, stars(i).coerceIn(1, 4), false, keepSlot(i) || (dummyRound == roundNo && i == dummySlot) || check.blocked("продать со скамейки", i)) }
        for (i in 0..2) { h.shop[i] = s12(shop[i]) ?: -1; h.arrow[i] = arrows[i] }
        h.others = foes.copies(roundNo)
        h.mod = mod; h.trades = trades; h.first = !battle && !boughtRound; h.gift = gift; h.marked = false
        if (emblem >= 0 && emblemOn != null) for (i in 0 until h.n) if (h.field[i] && com.mergetacticsai.map.S12.troops[h.id[i]].id == emblemOn) { h.emblem[i] = emblem; h.marked = true; break }
        if (mod == com.mergetacticsai.strategy.Mod.MYSTERY_SHOP && shop.any { it != null }) h.shop[2] = Hand.MYSTERY
        // Карточка без пары, а такое войско 1★ уже на руках — значит, она села. На записи 0.22.0 бот 11 раз посчитал её дважды, решил, что скамейка полная, и продал лишнего.
        flying?.takeIf { f -> t - f.at < 800 && (f.arrow || f.troopId == null || (0 until h.n).none { h.star[it] == 1 && com.mergetacticsai.map.S12.troops[h.id[it]].id == f.troopId }) }?.let { f ->
            val u = s12(f.troopId); val twin = if (u == null || !f.arrow) -1 else (0 until h.n).firstOrNull { h.id[it] == u && h.star[it] == 1 && !h.stuck[it] } ?: -1
            if (twin >= 0) { h.star[twin] = 2; h.stuck[twin] = true }
            else if (!f.arrow && h.n < Hand.MAX) { handRef[h.n] = -1; h.add(u ?: commoner, 1, !battle && !full, true) }
        }
        // На записи 0.13.0 игра показала стрелку у всех 59 настоящих пар, а 11 «пар» без стрелки оказались ошибкой бота.
        h.strict = true
        val on = h.onField()
        // Счётчик на экране тоже отстаёт: войско уже стоит, а место «ещё есть».
        val filled = on >= FoeBook.cap(roundNo) && placedAt.values.any { t - it < 1200 }
        h.cap = if (battle || full || filled) on else maxOf(on + 1, FoeBook.cap(roundNo))
        h.elixir = elixir; h.round = roundNo.coerceAtLeast(1); h.left = left; h.battle = battle; h.hp = if (ownHp > 0) ownHp else 10; h.merges = mergesDone
        duchess = position().combat.ruler == ItemBook.DUCHESS
        // Капля за слияние — у Императрицы духов. Герцогиня её не даёт, и ждать её нельзя: иначе бот рассчитывает на эликсир, которого не будет.
        h.empress = !duchess
        if (duchess && !duchessSaid) { duchessSaid = true; log("Правитель — Герцогиня кинжалов: кинжал сначала лучшему стрелку, потом Валькирии от ${ItemBook.VALK_STARS}★; Валькирия входит в сборку") }
        // Сборка, выбранная игроком, важнее расчёта: её войска цениться будут выше.
        var fav = 0L
        if (k.placeSel.isNotEmpty() || k.policy.traits.isNotEmpty()) for ((id, ix) in com.mergetacticsai.map.S12.index) if (CycleStrategy.inBuild(k.troops[id]?.trait, id, build)) fav = fav or (1L shl ix)
        brain.phased = fav == 0L; brain.keepBest = true; brain.iron3 = 1; brain.iron2 = 5; brain.ease = 18f; brain.firstFav = .6f; brain.hold = true; brain.edgeKeep = true; brain.edgeFav = 6f; brain.edgeGain = 20f; brain.edgeHold = .5f; brain.edgeBuy = .2f; brain.edgeAt = if (battle) (0 until h.n).firstOrNull { handRef[it] == 104 } ?: -1 else -1; val axeOwner = carrier(); brain.carry = if (axeOwner >= 0) axeOwner else if (mod == com.mergetacticsai.strategy.Mod.INVISIBILITY_TILE) com.mergetacticsai.map.S12.index[MINI_ID] ?: -1 else -1; brain.carryK = 1f; brain.carryBuy = if (axeOwner >= 0 || roundNo < 2) 1f else 8f; brain.carryHold = if (axeOwner >= 0) 0f else 3f; brain.heavy = 20f; brain.heavyFrom = 3; brain.tankK = 1.25f; brain.lastBuy = .05f; brain.hole = 1
        // Валькирия от 2★ у Герцогини — хозяйка кинжала: её не продаём ради прокрутки и держим в составе. Топор Хлопушки важнее.
        if (duchess && axeOwner < 0) { val v = com.mergetacticsai.map.S12.index.getValue("valkyrie"); if ((0 until h.n).any { h.id[it] == v && h.star[it] >= ItemBook.VALK_STARS }) { brain.carry = v; brain.carryK = 1f; brain.carryBuy = 1f; brain.carryHold = 3f } }
        // Игрок ничего не выбрал — тянемся к сборке топ-игроков, но не в ущерб силе: чужое войско 3★ всё равно важнее своего 1★.
        if (fav != 0L) { brain.fav = fav; brain.favK = 1.5f; brain.endK = 0f; brain.bossK = 1f; brain.bossBuy = 0f; brain.tankBuy = 0f; brain.ironTank = 99 } else { brain.fav = if (duchess) Brain.DUCHESS_MASK else Brain.PRO_MASK; brain.favK = Brain.PRO_K; brain.endK = Brain.PRO_END; brain.bossK = 3f; brain.bossBuy = 10f; brain.tankBuy = 5f; brain.bossFrom = 5; brain.ironTank = 5 }
    }

    private fun handText() = (0 until hand.n).joinToString(", ") { i -> val r = handRef[i]
        (if (r >= 100) "с${r - 99}" else if (r < 0) "летит" else HexMap.label(HexGrid.cells[r].toHex())) + "=" + com.mergetacticsai.map.S12.troops[hand.id[i]].id + "*".repeat(hand.star[i]) + if (hand.stuck[i]) "!" else "" }

    /** Последний прочитанный эликсир. */
    private var lastElixir = 5
    /** Войска, в имени которых бот уже засомневался в этом раунде, и с какого времени магазин ему противоречит. */
    private val doubted = mutableSetOf<Int>()
    private val doubtAt = HashMap<Int, Long>()

    /** На руках «пара» карточке, а стрелки над ней нет — значит, войско записано не под своим именем. Забываем имя: бот посмотрит окно войска. */
    private fun doubt(cards: List<ShopCard>, bench: BooleanArray, stars: IntArray, occ: List<Boolean>, now: Long) {
        val odd = HashSet<Int>()
        for (c in cards) if (c.troopId != null && !c.arrow) {
            for (i in 0 until 5) if (bench[i] && stars[i] == 1 && held[i]?.troopId == c.troopId) odd += 100 + i
            for ((ix, u) in board) if (occ[ix] && u.stars == 1 && fieldNow[HexGrid.cells[ix].toHex()] == 1 && u.troopId == c.troopId && ix !in fixed) odd += ix
        }
        doubtAt.keys.retainAll(odd)
        for (r in odd) if (!sees(r) && r !in doubted && now - doubtAt.getOrPut(r) { now } > 450) {
            doubted += r; strangeTries.remove(r); strangeSince.remove(r)
            log("Игра не показывает пару для «${(if (r >= 100) held[r - 100]?.troopId else board[r]?.troopId)?.let { knowledge().troops[it]?.name }}» — имя войска неверное, проверю")
            if (r >= 100) held[r - 100] = null else board.remove(r)
        }
    }

    /** Ход нового стратега в расстановке. */
    private suspend fun brainStep(bmp: Bitmap, now: Long, k: LoopKnowledge, build: Build, bench: BooleanArray, stars: IntArray, cards: List<ShopCard>, sigs: LongArray, full: Boolean, left: Float, w: Int, h: Int, ids: List<String>?, early: Boolean) {
        val occ = occupiedCells(bmp)
        syncBoard(occ)
        val elixir = elixirNow(bmp, now)?.let { purse.see(it, now) }
        if (elixir != null) lastElixir = elixir
        if (!early) lookAxe(bmp, now)
        if (!early) doubt(cards, bench, stars, occ, now)
        val star: (Int) -> Int = { i -> if (stars[i] > 0) stars[i] else benchMem[i].coerceAtLeast(1) }
        // Почти две секунды в конце уходит на предметы и перестановки. На записи 0.15.0 их не хватило: Бандитка 2★ осталась на скамейке, а Рыцарь 1★ вышел в бой.
        fillHand(occ, bench, star, cards.map { it.troopId }, elixir ?: lastElixir, full, left - 1.8f, false, build, k, cards.map { it.arrow })
        // Стрелки дорисовываются последними: на раннем кадре верим своей памяти о войсках.
        hand.strict = !early
        guessMod(bench, stars, now); readGift(bmp, occ, now)
        ownBoard = board.values.filter { !FieldFixer.isPseudo(it.troopId) }.map { Seen(it.troopId, it.stars) }
        hand.bonus = (mergesDone - mergesAtStart).coerceIn(0, 5)
        // Взгляд вперёд с новой оценкой продажи больше ничего не даёт (−0,003 ± 0,020 к месту): решаем сразу.
        brain.bold = 1f
        val move = brain.decide(hand)
        if (hand.first && move.kind == Turn.Kind.BUY && (mod == com.mergetacticsai.strategy.Mod.FIRST_FREE || mod == com.mergetacticsai.strategy.Mod.FIRST_CHOICE)) {
            val s = com.mergetacticsai.map.S12.troops; val u = hand.shop[move.a]
            if (u >= 0) regrets.first(hand.shop.filter { it >= 0 }.map { s[it].id }, s[u].id, if (mod == com.mergetacticsai.strategy.Mod.FIRST_CHOICE) 2 else 1, hhmmss())
        }
        val spin = hand.left > brain.p.tail
        checkHold(occ, full, now)
        planDetails = "Эликсир: ${elixir ?: "не прочитан"}"
        val seen = "ВИЖУ р$roundNo здоровье=$ownHp соперник=${foeId ?: "?"} слияний=$mergesDone${if (spin) " круг" else ""} эликсир=${elixir ?: "?"} время=${"%.2f".format(ScreenState.timeLeft(bmp))} поле=${if (full) "полное" else "есть место"} | магазин: " +
            cards.joinToString(", ") { "${it.troopId ?: "?"}${it.cost ?: ""}${if (it.affordable) "+" else "-"}${if (it.arrow) "↑" else ""}" } + " | руки: " + handText() + " | смелость=${brain.bold} сила=${"%.1f".format(brain.power(hand, brain.best(hand)))} → $move"
        if (seen != lastSeen) { lastSeen = seen; com.mergetacticsai.record.ScreenRecorder.note(seen) }
        // Продажа ещё не видна на экране: купить можно, а всё остальное подождёт кадр.
        if (pendingSell != null && move.kind != Turn.Kind.BUY) return
        // Эликсир не прочитан — не значит, что его нет: из-за этого бот продавал 3★ с полным кошельком. Цифра вернётся через миг.
        if (elixir == null && move.kind == Turn.Kind.SELL && now - digitsAt < 4000) return
        // Награда лежит шаром на поле, а скамейка полная: продаём самое ненужное. Слот не занимаем, пока не заберём.
        if (spheres.isNotEmpty() && sphereRuns > 0 && now >= sphereRestUntil && !(hand.left > 0f && move.kind == Turn.Kind.BUY && hand.paired(move.a))) {
            if (slotWanted) { val i = brain.spare(hand); if (i >= 0) { sellBench(handRef[i] - 100, "место для награды из шара", k, w, h); return } }
            else if (bench.count { it } == 4 && move.kind == Turn.Kind.BUY && full) return
        }
        check.wait(spin && move.kind == Turn.Kind.WAIT, elixir ?: 0, now)
        if (left < 0.6f) return
        // Своих незнакомцев не продаём не глядя: под «незнакомым войском» однажды оказался Мегарыцарь 3★.
        val target = when (move.kind) { Turn.Kind.SELL -> handRef[move.a]; Turn.Kind.SWAP -> handRef[move.b]; else -> -1 }
        if (target >= 0 && left > 2f && unsure(target)) return
        if (move.kind == Turn.Kind.SWAP && left > 2f && handRef[move.a] >= 0 && unsure(handRef[move.a])) return
        if (target >= 0 && left > 2.5f && (if (target >= 100) held[target - 100] == null else target !in board) && (strangeTries[target] ?: 0) < 2 && look(target, k)) return
        // Поле соперника смотрим раз за раунд. Крутить не на что — подробно, с именами; иначе быстро, в самом конце круга.
        val idle = spin && move.kind == Turn.Kind.WAIT && left > brain.p.tail + 3f
        // Без глаз быстрый просмотр имён не даёт: он нужен, только если этот соперник уже встречался. Вслепую расстановка не становится лучше.
        val met = k.eyes != null || foes.get(foeId)?.units.orEmpty().let { u -> u.isNotEmpty() && u.count { it.id != UNKNOWN } * 2 >= u.size }
        // Посмотрели давно, а делать всё ещё нечего — глянем ещё раз: соперник мог переставить войска.
        val late = spin && move.kind == Turn.Kind.WAIT && peekRound == roundNo && now - peekAt > 6000 && left > brain.p.tail + 1f && left < brain.p.tail + 4f
        if ((roundNo != peekRound || late) && peekFails < 3 && foeId != null && (late || idle || (met && roundNo > 1 && left > brain.p.tail + 1f && left < brain.p.tail + 3f))) {
            if (peek(bmp, k, if (idle && !late) ((left - brain.p.tail - 1f) * 1000).toLong().coerceIn(1500L, 3800L) else 0L)) { against = null; aimed = null; return }
        }
        // Кинжал меняет хозяина в паузе или в конце прокрутки: полторы секунды в разгар слияний дороже.
        if (duchess && !early && left > 2.2f && (move.kind == Turn.Kind.WAIT || left < brain.p.tail + 4f || pendingItem != null) && daggerStep(k, bmp, build, occ, bench, w, h)) return
        when (move.kind) {
            Turn.Kind.PUT -> { if (handRef[move.a] >= 100 && (placeGate.canTry() || badCells.size < 3) && putUnit(handRef[move.a] - 100, hand.id[move.a], hand.star[move.a], occ, w, h)) return }
            // Кого в этом раунде уже вывели обменом, обратно не убираем: иначе бот гоняет двоих туда-сюда, а время идёт.
            Turn.Kind.SWAP -> if (board[handRef[move.b]]?.let { it.troopId to it.stars } in swappedIn) {}
                else if (handRef[move.a] >= 100 && swapMiss < 2) { if (left > 1.2f && swapIn(handRef[move.a] - 100, handRef[move.b], hand.id[move.a], hand.star[move.a], k, w, h)) return }
                else if (left > 2f && sellFromField(handRef[move.b], board[handRef[move.b]]?.let { unitName(k, it) } ?: "незнакомое войско", "место для войска сильнее", w, h)) return
            else -> {}
        }
        if (!spin && left < 1.75f && move.kind != Turn.Kind.PUT && shuffleBack(k, occ, w, h)) return
        if (left > 1.2f && dummyIn(occ, bench, w, h, now)) return
        if (!spin && left > 1.4f && tileMove(k, occ, w, h)) return
        if (!spin && left > 1f && benchEdge(k, bench, stars, w, h, now)) return
        if (!spin && left > 1f) {
            if (handleItem(k, bmp, build, w, h)) return
            if (arrange(k, bmp, w, h)) return
        }
        when (move.kind) {
            Turn.Kind.BUY -> { val c = cards[move.a]
                if (!c.affordable || left < 1.2f) return
                if (shopSince == 0L) shopSince = now
                if (!modLogged && !boughtRound && now - shopSince < 1500) return
                planReason = if (hand.paired(move.a)) "слияние" else "ищу пару"
                val out = if (comboBad < 3 && ids != null && elixir != null) freed(move.a, elixir, left) else -1
                val e = elixir ?: 0; val cost = hand.cost(move.a); val back = if (out >= 0) Hand.refund(hand.id[out], hand.star[out]) else 0; val slot = if (out >= 0) handRef[out] - 100 else -1
                buyCard(move.a, cards, sigs, k, w, h, ids, early)
                // Пока новые карточки вылетают, купить нельзя, а продажа закрывает магазин ещё на 0,4 с. Начинаем её сразу: обе паузы идут вместе.
                val p = pendingBuy
                if (slot >= 0 && p != null && p.at >= now) {
                    delay(60)
                    p.combo = true; quickSoldFor = lastBuyTapAt; purse.sold(e - cost, back, System.currentTimeMillis())
                    sellBench(slot, if (e - cost <= 2) "эликсир на прокрутку" else "место под следующую карточку", k, w, h, rich = e - cost >= RICH)
                } }
            Turn.Kind.SELL -> { val r = handRef[move.a]; purse.sold(lastElixir, Hand.refund(hand.id[move.a], hand.star[move.a]), now); val why = "эликсир сейчас нужнее (вернёт ${Hand.refund(hand.id[move.a], hand.star[move.a])})"
                if (r >= 100) sellBench(r - 100, why, k, w, h, rich = elixir != null && elixir >= RICH) else sellFromField(r, board[r]?.let { unitName(k, it) } ?: "незнакомое войско", why, w, h) }
            else -> if (now - lastPlanAt > 10000) { lastPlanAt = now; log(if (spin) "Крутить пока не на что" else "Поле готово к бою") }
        }
    }

    /**
     * Кого со скамейки продать сразу вслед за покупкой карточки [i]: место под следующую (денег много) или готовое 2★ (кошелёк пуст). Номер в [hand] или -1.
     * Новый магазин для этого решения не нужен: так же бот решает и в [quickSell], только на 0,3 с позже.
     */
    private val after = Hand()
    private fun freed(i: Int, elixir: Int, left: Float): Int {
        val u = hand.shop[i]
        if (hand.first || u < 0 || pendingSell != null || sellFails > 0 || slotWanted || left - 1.8f < brain.p.tail + 3f) return -1
        after.set(hand); after.elixir = elixir - hand.cost(i); after.left = hand.left - .5f
        if (after.elixir < 0 || after.elixir in 3..5) return -1
        val twin = if (hand.paired(i)) (0 until hand.n).firstOrNull { hand.id[it] == u && hand.star[it] == 1 && !hand.stuck[it] } ?: return -1 else -1
        if (twin >= 0) after.star[twin] = 2 else after.add(u, 1, hand.onField() < hand.cap)
        val o = if (after.elixir <= 2) brain.cash(after) else brain.ahead(after)
        if (o < 0 || o >= hand.n || o == twin) return -1
        val r = handRef[o]; return if (r < 100 || held[r - 100]?.troopId == null || unsure(r)) -1 else o
    }

    /** Раунд, в котором чучело уже унесли, и слот, куда: пока полоска мигает, бот может принять его за недавнюю покупку. */
    private var dummyRound = 0
    private var dummySlot = -1

    /** Особая клетка: при обычной расстановке её обходим. На полезную бойца ставит [tileMove]. */
    private fun badTile(): Int? = tile?.takeIf { tileVotes >= 3 }
    /** Боец на полезной клетке: до боя его не двигаем. */
    private fun pinned(occ: List<Boolean>): Int? = badTile()?.takeIf { tileKind() > 0 && occ[it] && board[it]?.troopId in com.mergetacticsai.map.S12.index }
    private val DUMMY_CELLS = intArrayOf(2, 1, 3, 0, 4, 7, 6, 8)

    /** Чучело со скамейки — вперёд, на середину: принимает первые удары, а слот освобождается для прокрутки. */
    private suspend fun dummyIn(occ: List<Boolean>, bench: BooleanArray, w: Int, h: Int, now: Long): Boolean {
        // Чучело одно: если оно уже на поле, на скамейке бот просто обознался.
        if (dummyTries >= 2 || now - dummyAt < 900 || pendingPlace != null || pendingSell != null) return false
        // Здание из «Зданий — тренировки» — отдельно: чучелу оно не мешает.
        val dolls = dummyCells.filter { it != building }
        if (dolls.isNotEmpty() && building < 100) {
            // Игра сама поставила его в задний ряд. На записи 0.20.0 оно простояло там всю катку и не приняло ни одного удара.
            val from = dolls.singleOrNull()?.takeIf { it >= 2 * HexGrid.COLS && occ[it] } ?: return false
            val to = DUMMY_CELLS.firstOrNull { it < 2 * HexGrid.COLS && !occ[it] && !justPlaced(it) && it != badTile() } ?: return false
            val a = HexGrid.cells[from]; val b = HexGrid.cells[to]
            if (!act { GestureController.drag(a.x * w, (a.y - 0.012f) * h, b.x * w, b.y * h) }) return false
            dummyAt = now; dummyTries++; if (building == from) building = to; dummyCells -= from; fixed -= from; votes.remove(from); dummyCells += to; fixed += to; cellSeenAt[to] = now
            log("Переношу чучело вперёд (ряд ${b.row - HexGrid.FIRST_ROW + 1}, клетка ${b.col + 1})")
            delay(Timing.placeDelayMs)
            return true
        }
        val slot = dummyBench.firstOrNull { bench[it] && (building < 100 || building == 100 + it) } ?: return false
        val to = badTile()?.takeIf { !occ[it] && tileKind() == 0 && building != 100 + slot } ?: DUMMY_CELLS.firstOrNull { !occ[it] && !justPlaced(it) && it != badTile() } ?: return false
        val c = HexGrid.cells[to]
        if (!act { GestureController.drag(ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, c.x * w, c.y * h) }) return false
        // Запоминаем клетку сразу: новую полоску на ней бот принимал за только что купленное войско.
        dummyAt = now; dummyTries++; dummyCells += to; fixed += to; cellSeenAt[to] = now; if (building == 100 + slot) building = to
        log("Ставлю ${if (building == to) "здание" else "чучело"} вперёд (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1}): места бойца оно не занимает")
        delay(Timing.placeDelayMs)
        return true
    }

    private var echoSwaps = 0
    private var echoFails = 0
    private var echoAt = 0L
    private var echoFrom = -1

    /**
     * «Эхо-скамейка» копирует войско из крайнего правого слота, поэтому к концу расстановки кладём туда самое дорогое: в самоигре это +0,05 места.
     * Поле уже собрано, так что переносим только тех, кто остался на скамейке.
     */
    private fun benchEdge(k: LoopKnowledge, bench: BooleanArray, stars: IntArray, w: Int, h: Int, now: Long): Boolean {
        if (mod != com.mergetacticsai.strategy.Mod.ECHO_BENCH || echoFails >= 2) return false
        if (echoAt > 0L) {
            if (now - echoAt < 700) return false
            if (!bench[4]) { echoFails++; if (echoFails == 2) log("Войско на скамейке не переставляется — оставляю как есть") } else if (echoFrom >= 0 && held[4] == null) { held[4] = held[echoFrom]; if (!bench[echoFrom]) held[echoFrom] = null }
            echoAt = 0L; return false
        }
        // Кого копировать, решает стратег: Босс-бандитка и танки сборки, а дороже всего копия, после которой войско на поле станет на звезду выше. Крайний слот занят войском похуже — меняем их местами тем же жестом.
        fun worth(i: Int) = if (held[i]?.troopId == null) null else (0 until hand.n).firstOrNull { handRef[it] == 100 + i }?.let { brain.edgeWorth(hand, it) }
        if (bench[4] && (4 in fixedSlots || held[4]?.troopId == null || echoSwaps >= 2)) return false
        val i = (0 until 4).filter { bench[it] && it !in fixedSlots && worth(it) != null }.maxByOrNull { worth(it)!! } ?: return false
        if (bench[4] && worth(i)!! < (worth(4) ?: 0f) + 1.5f) return false
        if (!act { GestureController.drag(ScreenRegions.benchX[i] * w, ScreenRegions.BENCH_Y * h, ScreenRegions.benchX[4] * w, ScreenRegions.BENCH_Y * h) }) return false
        if (bench[4]) {
            // Имена меняем сразу; если игра их местами не поменяла, глаза через миг вернут прежние, и после двух попыток за раунд бот отстанет.
            echoSwaps++; val x = held[4]; held[4] = held[i]; held[i] = x; val z = benchMem[4]; benchMem[4] = benchMem[i]; benchMem[i] = z; mute(100 + i, 104)
            log("«${k.troops[held[4]?.troopId]?.name}» — в крайний слот вместо «${k.troops[x?.troopId]?.name}»: оттуда режим каждый раунд даёт копию"); echoAt = now; echoFrom = -1
            return true
        }
        echoAt = now; echoFrom = i
        log("«${k.troops[held[i]?.troopId]?.name}» — в крайний слот: оттуда режим каждый раунд даёт копию")
        return true
    }

    /**
     * Клетка-пружина и клетка невидимости. Кому на них стоять, решает симулятор против войск соперника; если соперника не видели, на пружину идёт
     * ближний боец с самым большим уроном, а невидимость без расчёта не трогаем: наугад она чаще вредит.
     */
    private val MINI_ID = "mini_pekka"
    private suspend fun tileMove(k: LoopKnowledge, occ: List<Boolean>, w: Int, h: Int): Boolean {
        val t = badTile() ?: return false; val kind = tileKind()
        if (kind == 0 || pendingRelocate != null || relocFails >= 3 || tileDone >= 3 || (occ[t] && t in fixed)) return false
        val s12 = com.mergetacticsai.map.S12
        val cells = board.keys.filter { occ[it] && it !in fixed && board.getValue(it).troopId in s12.index }; if (cells.isEmpty()) return false
        fun dps(ix: Int) = board.getValue(ix).let { u -> s12.troops[s12.index.getValue(u.troopId)].let { it.dmg[(u.stars - 1).coerceIn(0, it.dmg.size - 1)] / it.hit } }
        val foe = (if (peekRound == roundNo && foeUnits.isNotEmpty()) FoeBook.known(foeUnits.values.toList()) else foeNow())?.takeIf { it.isNotEmpty() }
        // Невидимость: первым делом Mini P.E.K.K.A — пять секунд его не бьют, и он доживает до блинчика, который даёт союзнику звезду. Так играют на видео с этим
        // режимом (клетку он занимает каждый раунд), и в симуляторе это +2,5 ±0,9 % побед на клетке спереди и +1,3 ±0,6 % сзади.
        val mini = if (kind == 2) cells.filter { board.getValue(it).troopId == MINI_ID }.maxByOrNull { board.getValue(it).stars } else null
        val pick = mini ?: if (foe != null) fight.stand(FoeBook.team(cells.map { FightUnit(board.getValue(it).troopId, board.getValue(it).stars, it) }), FoeBook.team(foe), t, kind, movable = { board.getValue(cells[it]).troopId != STAR_ID })?.let { cells[it] }
            else if (kind == 1) cells.filter { range(board.getValue(it).troopId) <= 1 }.maxByOrNull { dps(it) }
            // Соперника не видели: спереди от невидимости выигрывают Мушкетёр и Лучница (+2,9 %), сзади — почти никто.
            else if (t / HexGrid.COLS <= 1) cells.filter { board.getValue(it).troopId in setOf("musketeer", "archer") }.maxByOrNull { board.getValue(it).stars } else null
        if (pick == null || pick == t) { tileDone = 3; return false }
        tileDone++
        // Клетка появилась под другим бойцом: сначала он отходит, потом встаёт выбранный.
        if (occ[t]) {
            val to = Formation.cell(role(board[t]?.troopId)) { occ[it] || justPlaced(it) || it in badCells || it == t } ?: return false
            return relocate(t, to, "освобождаю особую клетку", k, w, h)
        }
        tileDone = 3
        return relocate(pick, t, if (kind == 1) "на клетку-пружину: прыгнет в тыл врага" else if (pick == mini) "на клетку невидимости: доживёт до блинчика и поднимет союзнику звезду" else "на клетку невидимости: 5 секунд его не бьют", k, w, h)
    }

    /** Со скамейки на поле: стрелок — в нижний ряд, боец — вперёд, от краёв к центру. */
    private suspend fun putUnit(slot: Int, id: Int, star: Int, occ: List<Boolean>, w: Int, h: Int, soft: Boolean = false): Boolean {
        val troop = held[slot]?.troopId
        val planned = position().plan.takeIf { it.isNotEmpty() && troop != null }?.let { SwapPlanner.planned(it, troop!!) }.orEmpty()
            .mapNotNull { it.toGrid() }.map { HexGrid.indexOf(it) }.firstOrNull { !occ[it] && !justPlaced(it) && it !in badCells }
        val to = planned ?: Formation.cell(role(com.mergetacticsai.map.S12.troops[id].id)) { occ[it] || justPlaced(it) || it in badCells || it == badTile() } ?: return false
        val c = HexGrid.cells[to]
        if (!act { GestureController.drag(ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, c.x * w, c.y * h) }) return false
        log("Выставляю «${troop?.let { knowledge().troops[it]?.name } ?: "войско"}» $star★ (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1})")
        pendingPlace = PendingPlace(slot, to, System.currentTimeMillis(), troop?.let { PlacedUnit(it, star) }, soft)
        movedTo += to; placedAt[to] = System.currentTimeMillis(); placedFrom[to] = slot
        delay(Timing.placeDelayMs)
        return true
    }

    /**
     * Меняем местами войско со скамейки и войско на поле одним перетаскиванием: игра сама отправляет второго на скамейку (видно на записи 0.25.0,
     * раунд 1). До 0.26.0 бот ради места продавал бойца с поля и терял его копии: в самоигре это стоило 0,10 места.
     */
    private suspend fun swapIn(slot: Int, cell: Int, id: Int, star: Int, k: LoopKnowledge, w: Int, h: Int): Boolean {
        val c = HexGrid.cells[cell]; val out = board[cell]
        val inn = PlacedUnit(held[slot]?.troopId ?: com.mergetacticsai.map.S12.troops[id].id, star)
        // Одинаковых с одной звездой быть не может: имя на клетке устарело, смотрим ещё раз.
        if (out?.troopId == inn.troopId && out.stars == star) { votes.remove(cell); agreed.remove(cell); board.remove(cell); return false }
        if (!act { GestureController.drag(ScreenRegions.benchX[slot] * w, ScreenRegions.BENCH_Y * h, c.x * w, c.y * h) }) return false
        log("Меняю местами: «${unitName(k, inn)}» $star★ на поле, «${out?.let { unitName(k, it) } ?: "незнакомое войско"}» на скамейку (ряд ${c.row - HexGrid.FIRST_ROW + 1}, клетка ${c.col + 1})")
        swappedIn += inn.troopId to inn.stars
        board[cell] = inn; held[slot] = out?.let { heldFor(it, k) }; benchMem[slot] = out?.stars ?: 1
        for (r in intArrayOf(cell, 100 + slot)) { votes.remove(r); agreed.remove(r) }
        equipped.remove(cell); missingSince.remove(cell); against = null; aimed = null
        // На клетке теперь другой: если раньше сюда уже кого-то ставили, новичок считался «расставленным», и мушкетёр оставался в первом ряду.
        movedTo.remove(cell)
        pendingSwap = PendingSwap(slot, cell, System.currentTimeMillis(), inn, out)
        delay(Timing.placeDelayMs)
        return true
    }

    private suspend fun buyCard(pick: Int, cards: List<ShopCard>, sigs: LongArray, k: LoopKnowledge, w: Int, h: Int, ids: List<String>? = null, early: Boolean = false) {
        val pc = cards[pick]
        val ok = act { GestureController.tap(ScreenRegions.cardX[pick] * w, ScreenRegions.CARD_Y * h) }
        if (ok) {
            log("${planReason.replaceFirstChar { it.uppercase() }}: покупаю карточку ${pick + 1}" + (pc.troopId?.let { " «" + (k.troops[it]?.name ?: it) + "»" } ?: "") +
                ": цена " + (pc.cost?.let { "$it эликсира" } ?: "не прочитана") +
                (pc.trait?.let { ", свойство «${traitName(it, k)}»" } ?: "") + (if (pc.arrow) " (слияние)" else ""))
            val jid = journal?.log("BUY", "Покупка: карточка ${pick + 1}" + (pc.troopId?.let { " «" + (k.troops[it]?.name ?: it) + "»" } ?: ""),
                planReason,
                "Цена: ${pc.cost?.let { "$it эликсира" } ?: "не прочитана"}\nСвойство: ${pc.trait?.let { traitName(it, k) } ?: "не определено"}\nСлияние: ${pc.arrow}\n" + planDetails, "PLANNED") ?: -1L
            boughtShop = sigs; boughtIds = ids; tapped()
            if (pc.troopId != null && (!pc.arrow || held.none { it?.troopId == pc.troopId })) guess = Guess(pc.troopId, fieldNow, System.currentTimeMillis(), pc.arrow)
            pendingBuy = PendingBuy(pick, sigs[pick], pc.cost, pc.trait, pc.troopId, System.currentTimeMillis(), jid, pc.arrow || (early && hand.paired(pick)), ids, early)
        }
        delay(Timing.buyDelayMs)
    }
}
