package io.github.gthibo.leavenlock.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionState
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.ui.components.BrandLockup
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.CardTone
import io.github.gthibo.leavenlock.ui.components.IconWell
import io.github.gthibo.leavenlock.ui.components.LabelTone
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgCard
import io.github.gthibo.leavenlock.ui.components.PgLabel
import io.github.gthibo.leavenlock.ui.components.PorcelainMark
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.permissions.AppPermission
import io.github.gthibo.leavenlock.ui.permissions.openAppInfo
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText
import kotlinx.coroutines.launch

/** One welcome page: an explanation, or a permission with the reason it's asked for. */
private sealed interface OnboardPage {
    /** [icon] null = show the LEAVE/LOCK mark (welcome page). */
    data class Info(val icon: Int?, val titleRes: Int, val bodyRes: Int) : OnboardPage
    data class Permission(val permission: AppPermission) : OnboardPage
}

/**
 * Welcome → how it works → safety → privacy → one page per permission (asked only when you tap Allow, each
 * with its reason) → what's left to set up. Nothing is requested before the permission pages.
 */
private val pages: List<OnboardPage> = buildList {
    add(OnboardPage.Info(null, R.string.onboarding_welcome_title, R.string.onboarding_welcome_body))
    add(OnboardPage.Info(R.drawable.ic_pg_bluetooth, R.string.onboarding_how_title, R.string.onboarding_how_body))
    add(OnboardPage.Info(R.drawable.ic_pg_lock, R.string.onboarding_safety_title, R.string.onboarding_safety_body))
    // Before any permission is asked: what the app does (and doesn't do) with your data.
    add(OnboardPage.Info(R.drawable.ic_pg_shield, R.string.onboarding_privacy_title, R.string.onboarding_privacy_body))
    AppPermission.applicable().forEach { add(OnboardPage.Permission(it)) }
    add(OnboardPage.Info(R.drawable.ic_pg_sliders, R.string.onboarding_setup_title, R.string.onboarding_setup_body))
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val c = Porcelain.colors
    val next: () -> Unit = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }

    // One state per permission page, made up front so the bottom button can read the current one.
    // After the system dialog, a grant moves on by itself; a denial stays so the page can explain.
    val permissionStates: Map<AppPermission, PermissionState> =
        pages.filterIsInstance<OnboardPage.Permission>().associate { page ->
            page.permission to rememberPermissionState(page.permission.permission) { granted ->
                if (granted && (pages[pager.currentPage] as? OnboardPage.Permission)?.permission == page.permission) {
                    next()
                }
            }
        }
    // Pages where the request was shown at least once, to tell "Android stopped asking" apart.
    var asked by rememberSaveable { mutableStateOf(setOf<String>()) }

    Box(Modifier.fillMaxSize().background(c.surface)) {
        Column(
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = PorcelainSpace.screenMargin, vertical = PorcelainSpace.s4),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BrandLockup(Modifier.weight(1f))
                PgButton(stringResource(R.string.onboarding_skip), onFinish, variant = ButtonVariant.Ghost)
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
                when (val page = pages[index]) {
                    is OnboardPage.Info -> InfoPage(page)
                    is OnboardPage.Permission -> PermissionPage(
                        permission = page.permission,
                        state = permissionStates.getValue(page.permission),
                        askedBefore = page.permission.name in asked,
                        onNotNow = next,
                    )
                }
            }

            PageDots(pager)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2), verticalAlignment = Alignment.CenterVertically) {
                if (pager.currentPage > 0) {
                    PgButton(
                        stringResource(R.string.onboarding_back),
                        { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        Modifier.weight(1f),
                        ButtonVariant.Secondary,
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                val last = pager.currentPage == pages.lastIndex
                val permission = (pages[pager.currentPage] as? OnboardPage.Permission)?.permission
                val state = permission?.let { permissionStates.getValue(it) }
                when {
                    // A permission still to grant: the main button asks for it.
                    state != null && !state.status.isGranted -> PgButton(
                        text = stringResource(R.string.perm_allow),
                        onClick = {
                            asked = asked + permission.name
                            state.launchPermissionRequest()
                        },
                        modifier = Modifier.weight(1f),
                    )
                    else -> PgButton(
                        text = stringResource(if (last) R.string.onboarding_get_started else R.string.onboarding_next),
                        onClick = { if (last) onFinish() else next() },
                        modifier = Modifier.weight(1f),
                        icon = if (last) null else R.drawable.ic_pg_arrow_right,
                    )
                }
            }
        }
    }
}

/** Page position as square lamp pixels. */
@Composable
private fun PageDots(pager: PagerState) {
    val c = Porcelain.colors
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = PorcelainSpace.s4)
            .semantics { contentDescription = "${pager.currentPage + 1} / ${pages.size}" },
        horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.pixelGap, Alignment.CenterHorizontally),
    ) {
        repeat(pages.size) { i ->
            Box(
                Modifier
                    .size(PorcelainSpace.pixel)
                    .background(if (i == pager.currentPage) c.teal else c.line),
            )
        }
    }
}

@Composable
private fun PageHero(icon: Int?) {
    PgCard(
        tone = CardTone.Hero,
        cut = 24.dp,
        pixels = listOf("w.w", ".d.", "w.m"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(PorcelainSpace.s6),
    ) {
        if (icon == null) {
            PorcelainMark(Modifier.height(96.dp))
        } else {
            IconWell(icon, size = 96.dp, iconSize = 48.dp)
        }
    }
}

@Composable
private fun InfoPage(page: OnboardPage.Info) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        PageHero(page.icon)
        Spacer(Modifier.height(PorcelainSpace.s6))
        Text(stringResource(page.titleRes), style = PorcelainText.status)
        Spacer(Modifier.height(PorcelainSpace.s3))
        Text(stringResource(page.bodyRes), style = PorcelainText.bodyLg, color = mutedText)
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
private fun PermissionPage(
    permission: AppPermission,
    state: PermissionState,
    askedBefore: Boolean,
    onNotNow: () -> Unit,
) {
    val context = LocalContext.current
    val granted = state.status.isGranted
    // Asked, refused, and Android no longer explains: it won't show the dialog again.
    val blocked = !granted && askedBefore && !state.status.shouldShowRationale
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
        PageHero(permission.iconRes)
        Spacer(Modifier.height(PorcelainSpace.s6))
        PgLabel(
            if (granted) stringResource(R.string.perm_allowed) else stringResource(permission.needRes),
            tone = if (granted) LabelTone.Teal else LabelTone.Neutral,
        )
        Spacer(Modifier.height(PorcelainSpace.s3))
        Text(stringResource(permission.titleRes), style = PorcelainText.status)
        Spacer(Modifier.height(PorcelainSpace.s3))
        Text(stringResource(permission.bodyRes), style = PorcelainText.bodyLg, color = mutedText)
        if (blocked) {
            Spacer(Modifier.height(PorcelainSpace.s3))
            Text(stringResource(R.string.perm_blocked), style = PorcelainText.body, color = Porcelain.colors.danger)
            PgButton(
                stringResource(R.string.perm_app_info),
                { openAppInfo(context) },
                Modifier.fillMaxWidth().padding(top = PorcelainSpace.s2),
                ButtonVariant.Secondary,
            )
        }
        if (!granted) {
            PgButton(
                stringResource(R.string.perm_not_now),
                onNotNow,
                Modifier.fillMaxWidth().padding(top = PorcelainSpace.s2),
                ButtonVariant.Ghost,
            )
        }
    }
}
