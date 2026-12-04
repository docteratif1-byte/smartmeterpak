package com.kodawick.smartmeterpak.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kodawick.smartmeterpak.SmartMeterApp

object Routes {
    const val HOME = "home"
    const val METERS = "meters"
    const val CALC = "calc"
    const val REPORTS = "reports"
    const val HISTORY = "history"
    const val SETTINGS = "settings"
    const val CHECK = "check"
    const val BILLS = "bills"
    const val TERMS = "terms"
    const val METER_NEW = "meter/new"
    const val SOURCES = "sources"
    const val ABOUT = "about"
    const val PRIVACY = "privacy"
    fun meterEdit(id: Long) = "meter/edit/$id"
    fun reading(id: Long) = "reading/$id"
    fun bill(id: Long) = "bill/$id"
    fun history(id: Long) = "history?meter=$id"
    fun fetch(company: String, mode: String, value: String, ru: String, meterId: Long) = "fetch/$company/$mode/$value?ru=$ru&meter=$meterId"

    /** "Check online" for a saved connection: gas companies use their own bill page mode. */
    fun checkOnline(company: String, isGas: Boolean, number: String, meterId: Long) =
        fetch(company, if (isGas) "gas" else "refno", number, "", meterId)
    fun billDetail(id: Long) = "savedbill/$id"
    fun payBill(id: Long) = "savedbill/$id?pay=true"
    fun billNew(meterId: Long, editId: Long = -1L) = "billnew?meter=$meterId&edit=$editId"
    fun bills(meterId: Long = -1L) = "bills?meter=$meterId"
}

/** Start screens another launch may ask for. Online bill pages are never opened this way. */
object StartRoute {
    private val ALLOWED = listOf(
        Regex("home|meters|calc|reports|check|settings|sources|about|privacy|terms|meter/new"),
        Regex("savedbill/\\d{1,12}(\\?pay=true)?"),
        Regex("(bill|reading|meter/edit)/\\d{1,12}"),
        Regex("history\\?meter=\\d{1,12}"),
        Regex("bills\\?meter=-?\\d{1,12}"),
    )

    fun allowed(route: String): Boolean = ALLOWED.any { it.matches(route) }

    fun accept(route: String?, token: String?, expected: String): String? {
        if (route.isNullOrBlank() || token.isNullOrEmpty()) return null
        if (!java.security.MessageDigest.isEqual(token.toByteArray(), expected.toByteArray())) return null
        return route.takeIf { allowed(it) }
    }
}

@Composable
fun AppNav(startRoute: String?) {
    val nav = rememberNavController()
    val app = LocalContext.current.applicationContext as SmartMeterApp
    val flow = remember { app.repo.states }
    val states by flow.collectAsState(initial = null)

    LaunchedEffect(startRoute) {
        if (!startRoute.isNullOrBlank() && startRoute != Routes.HOME) runCatching { nav.navigate(startRoute) }
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { DashboardScreen(nav, states) }
        composable(Routes.METERS) { MetersScreen(nav, states) }
        composable(Routes.CALC) { CalculatorScreen(nav) }
        composable(Routes.REPORTS) { ReportsScreen(nav, states) }
        composable(Routes.CHECK) { CheckBillScreen(nav, states) }
        composable(
            "fetch/{company}/{mode}/{value}?ru={ru}&meter={meter}",
            arguments = listOf(
                navArgument("company") { type = NavType.StringType },
                navArgument("mode") { type = NavType.StringType },
                navArgument("value") { type = NavType.StringType },
                navArgument("ru") { type = NavType.StringType; defaultValue = "" },
                navArgument("meter") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { e ->
            val a = e.arguments
            BillFetchScreen(
                nav, states,
                company = a?.getString("company") ?: "LESCO",
                mode = a?.getString("mode").orEmpty(),
                value = a?.getString("value").orEmpty().asciiDigits(),
                ru = if (a?.getString("ru") == "R") "R" else "",
                meterId = a?.getLong("meter") ?: -1L,
            )
        }
        composable(
            "bills?meter={meter}",
            arguments = listOf(navArgument("meter") { type = NavType.LongType; defaultValue = -1L }),
        ) { e -> SavedBillsScreen(nav, states, e.arguments?.getLong("meter") ?: -1L) }
        composable(
            "billnew?meter={meter}&edit={edit}",
            arguments = listOf(
                navArgument("meter") { type = NavType.LongType; defaultValue = -1L },
                navArgument("edit") { type = NavType.LongType; defaultValue = -1L },
            ),
        ) { e -> ManualBillScreen(nav, states, e.arguments?.getLong("meter") ?: -1L, e.arguments?.getLong("edit") ?: -1L) }
        composable(
            "savedbill/{id}?pay={pay}",
            arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("pay") { type = NavType.BoolType; defaultValue = false }),
        ) { e ->
            BillDetailScreen(nav, states, e.arguments?.getLong("id") ?: 0L, openPay = e.arguments?.getBoolean("pay") ?: false)
        }
        composable(Routes.TERMS) { TermsScreen(nav) }
        composable(
            "history?meter={meter}",
            arguments = listOf(navArgument("meter") { type = NavType.LongType; defaultValue = -1L }),
        ) { e -> HistoryScreen(nav, states, e.arguments?.getLong("meter") ?: -1L) }
        composable(Routes.SETTINGS) { SettingsScreen(nav) }
        composable(Routes.METER_NEW) { MeterEditScreen(nav, null) }
        composable("meter/edit/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            MeterEditScreen(nav, e.arguments?.getLong("id"))
        }
        composable("reading/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            AddReadingScreen(nav, states, e.arguments?.getLong("id") ?: 0L)
        }
        composable("bill/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
            BillScreen(nav, states, e.arguments?.getLong("id") ?: 0L)
        }
        composable(Routes.SOURCES) { SourcesScreen(nav) }
        composable(Routes.ABOUT) { AboutScreen(nav) }
        composable(Routes.PRIVACY) { PrivacyScreen(nav) }
    }
}
