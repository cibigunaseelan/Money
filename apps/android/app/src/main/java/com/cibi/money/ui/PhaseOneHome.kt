@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.EventRepeat
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.cibi.money.data.Card
import com.cibi.money.data.Debt
import com.cibi.money.data.EntryMode
import com.cibi.money.data.MoneyRepository
import com.cibi.money.data.UpcomingPayment
import com.cibi.money.data.balance
import com.cibi.money.data.formatAmountMinor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Pages reached from the More tab, in the groups they are listed under. */
private val moreSections =
    listOf(
        "Where it is" to
            listOf(
                "Accounts" to Icons.Rounded.AccountBalance,
                "Credit cards" to Icons.Rounded.CreditCard,
                "Lending" to Icons.Rounded.Handshake,
                "Investments" to Icons.AutoMirrored.Rounded.TrendingUp,
            ),
        "Plan ahead" to listOf("Savings goals" to Icons.Rounded.Savings, "Recurring bills" to Icons.Rounded.EventRepeat),
        "Records" to
            listOf(
                "Reports" to Icons.Rounded.BarChart,
                "Import statement" to Icons.Rounded.UploadFile,
                "Categories" to Icons.Rounded.Category,
            ),
        "App" to listOf("Settings" to Icons.Rounded.Settings),
    )

private const val HOME = 0
private const val BUDGET = 1
private const val ENTRIES = 2
private const val MORE = 3

@Composable
fun PhaseOneHome(
    ownerId: String,
    repository: MoneyRepository,
    busy: Boolean,
    message: String?,
    lockEnabled: Boolean,
    onSignOut: () -> Unit,
    onLockChanged: (Boolean) -> Unit,
    onMessage: (String?) -> Unit,
) {
    val accounts by remember(ownerId) { repository.accounts(ownerId) }.collectAsState(emptyList())
    val categories by remember(ownerId) { repository.categories(ownerId) }.collectAsState(emptyList())
    val budgets by remember(ownerId) { repository.budgets(ownerId) }.collectAsState(emptyList())
    val debts by remember(ownerId) { repository.phaseTwo.debts(ownerId) }.collectAsState(emptyList())
    val cards by remember(ownerId) { repository.phaseTwo.cards(ownerId) }.collectAsState(emptyList())
    val operations by remember(ownerId) { repository.operations(ownerId) }.collectAsState(emptyList())
    val legacy by remember(ownerId) { repository.legacyEntries(ownerId) }.collectAsState(emptyList())
    val recurringTemplates by remember(ownerId) { repository.phaseFour.templates(ownerId) }.collectAsState(emptyList())
    val recurringDecisions by remember(ownerId) { repository.phaseFour.decisions(ownerId) }.collectAsState(emptyList())
    val savingsGoals by remember(ownerId) { repository.phaseFour.goals(ownerId) }.collectAsState(emptyList())
    val savingsEvents by remember(ownerId) { repository.phaseFour.events(ownerId) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    // The add sheets open over whichever page is showing.
    var starting by remember { mutableStateOf<EntryStart?>(null) }
    var settling by remember { mutableStateOf<Debt?>(null) }
    var changingDue by remember { mutableStateOf<UpcomingPayment?>(null) }
    val stateHolder = rememberSaveableStateHolder()
    val morePages = rememberSaveableStateHolder()
    val submit: (suspend () -> Unit) -> Unit = { action -> submit(scope, onMessage, action) }
    val tabs = listOf("Home", "Budget", "Entries", "More")
    val icons =
        listOf(
            Icons.Rounded.Home,
            Icons.Rounded.AccountBalanceWallet,
            Icons.AutoMirrored.Rounded.ReceiptLong,
            Icons.Rounded.Menu,
        )
    val back = { section = null }

    fun open(page: String) {
        tab = MORE
        section = page
    }
    val payCard = { card: Card, amountMinor: Long? -> starting = EntryStart(EntryMode.TRANSFER, card.id, amountMinor) }
    val takeCash = { card: Card -> starting = EntryStart(EntryMode.TRANSFER, cashCardId = card.id) }
    val actions =
        HomeActions(
            onPayDue = { due ->
                due.card?.let { payCard(it, due.amountMinor) }
                settling = due.debt
            },
            onChangeDue = { changingDue = it },
            onAccounts = { open("Accounts") },
            onCards = { open("Credit cards") },
            onLoans = { open("Lending") },
            onInvestments = { open("Investments") },
        )
    val canAdd = accounts.any { !it.deleted && it.archivedAt == null }
    val addEntry = { starting = EntryStart() }.takeIf { canAdd }
    BackHandler(enabled = tab != HOME || section != null) {
        if (tab == MORE && section != null) section = null else tab = HOME
    }
    Scaffold { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 600.dp
            val select: (Int) -> Unit = {
                // Tapping the open More tab again returns to its list.
                if (it == tab) section = null
                tab = it
            }
            if (wide) AppRail(tabs, icons, tab, select)
            val retreat = rememberBarRetreat(tab to section)
            Box(Modifier.fillMaxSize().nestedScroll(retreat.watcher).padding(start = if (wide) RailWidth else 0.dp)) {
                CompositionLocalProvider(
                    LocalBottomBarInset provides if (wide) 0.dp else 84.dp,
                    LocalPageMessage provides message,
                    LocalBudgets provides budgets,
                    LocalAccountBalances provides accounts.associate { it.id to formatAmountMinor(balance(it, operations)) },
                ) {
                    stateHolder.SaveableStateProvider(tab) {
                        when (tab) {
                            HOME -> DashboardScreen(accounts, categories, debts, cards, operations, legacy, actions, addEntry)
                            BUDGET -> BudgetsScreen(ownerId, categories, budgets, cards, operations, repository, submit)
                            ENTRIES ->
                                EntriesScreen(
                                    ownerId,
                                    accounts,
                                    categories,
                                    debts,
                                    cards,
                                    operations,
                                    legacy,
                                    repository,
                                    submit,
                                    addEntry,
                                )
                            else ->
                                // The list and its pages move like an iOS navigation stack; the tab bar stays put.
                                AnimatedContent(
                                    targetState = section,
                                    transitionSpec = { push(forward = targetState != null) },
                                    label = "moreStack",
                                ) { shownSection ->
                                    Box(Modifier.fillMaxSize().background(Apple.colors.groupedBackground)) {
                                        morePages.SaveableStateProvider(shownSection ?: "list") {
                                            when (shownSection) {
                                                "Accounts" -> AccountsScreen(ownerId, accounts, operations, repository, submit, back)
                                                "Credit cards" ->
                                                    CardsScreen(
                                                        ownerId,
                                                        cards,
                                                        accounts,
                                                        categories,
                                                        operations,
                                                        repository,
                                                        submit,
                                                        payCard,
                                                        actions.onChangeDue,
                                                        takeCash,
                                                        back,
                                                    )
                                                "Lending" ->
                                                    DebtsScreen(
                                                        ownerId,
                                                        debts,
                                                        cards,
                                                        accounts,
                                                        categories,
                                                        operations,
                                                        repository,
                                                        submit,
                                                        actions.onCards,
                                                        actions.onChangeDue,
                                                        back,
                                                    ) { starting = it }
                                                "Investments" -> InvestmentsScreen(ownerId, accounts, operations, repository, submit, back)
                                                "Savings goals" ->
                                                    SavingsScreen(
                                                        ownerId,
                                                        savingsGoals,
                                                        savingsEvents,
                                                        accounts,
                                                        operations,
                                                        repository,
                                                        submit,
                                                        back,
                                                    )
                                                "Recurring bills" ->
                                                    RecurringScreen(
                                                        ownerId,
                                                        recurringTemplates,
                                                        recurringDecisions,
                                                        accounts,
                                                        categories,
                                                        debts,
                                                        cards,
                                                        repository,
                                                        submit,
                                                        back,
                                                    )
                                                "Reports" ->
                                                    ReportsScreen(accounts, categories, budgets, debts, cards, operations, onMessage, back)
                                                "Import statement" ->
                                                    StatementImportScreen(
                                                        ownerId,
                                                        accounts,
                                                        cards,
                                                        categories,
                                                        operations,
                                                        repository,
                                                        submit,
                                                        back,
                                                    )
                                                "Categories" -> CategoriesScreen(ownerId, categories, repository, submit, back)
                                                "Settings" ->
                                                    SettingsScreen(
                                                        ownerId,
                                                        repository,
                                                        busy,
                                                        lockEnabled,
                                                        onSignOut,
                                                        onLockChanged,
                                                        onMessage,
                                                        back,
                                                    )
                                                else -> MoreHub(onOpen = { section = it })
                                            }
                                        }
                                    }
                                }
                        }
                    }
                    Leaving(settling) { debt ->
                        SettleSheet(ownerId, debt, accounts, cards, operations, onDismiss = { settling = null }, onSave = {
                            submit { repository.saveOperation(it) }
                        })
                    }
                    Leaving(starting) { start ->
                        EntryEditor(
                            ownerId,
                            accounts,
                            categories,
                            debts,
                            cards,
                            operations,
                            null,
                            onDismiss = { starting = null },
                            onSave = { draft -> submit { repository.save(draft) } },
                            start = start,
                        )
                    }
                }
                Leaving(changingDue) { due ->
                    ChangeDueSheet(due, operations, onDismiss = { changingDue = null }, onSave = { change ->
                        submit { repository.correctOwed(ownerId, change) }
                    })
                }
                if (!wide) {
                    BottomEdge(Modifier.align(Alignment.BottomCenter))
                    GlassTabBar(
                        titles = tabs,
                        icons = icons,
                        selected = tab,
                        onSelect = select,
                        small = retreat.small,
                        modifier =
                            Modifier
                                .align(
                                    Alignment.BottomCenter,
                                ).padding(horizontal = Apple.gutter, vertical = 10.dp)
                                .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private fun submit(
    scope: CoroutineScope,
    onMessage: (String?) -> Unit,
    action: suspend () -> Unit,
) {
    scope.launch {
        try {
            action()
            onMessage(null)
        } catch (error: Exception) {
            onMessage(error.message ?: "Couldn't save the change. Try again.")
        }
    }
}

@Composable
private fun MoreHub(onOpen: (String) -> Unit) {
    Page("More", "Accounts, plans, records and settings.") {
        moreSections.forEach { (title, pages) ->
            item {
                SectionHeader(title)
                InsetGroup {
                    pages.forEachIndexed { index, (page, icon) ->
                        if (index > 0) CellDivider(start = 64.dp)
                        ValueRow(page, chevron = true, icon = icon, onClick = { onOpen(page) })
                    }
                }
            }
        }
    }
}
