package dev.david.tessel.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.david.tessel.design.MenuTheme
import dev.david.tessel.platform.store.Settings
import dev.david.tessel.platform.store.PerformancePreset
import dev.david.tessel.platform.store.FpsLimit
import dev.david.tessel.platform.store.EffectsQuality
import dev.david.tessel.platform.store.StickSize
import dev.david.tessel.platform.update.UpdateChannel
import dev.david.tessel.platform.update.UpdateState
import dev.david.tessel.platform.update.Updater
import dev.david.tessel.ui.components.BackButton
import dev.david.tessel.ui.components.Divider
import dev.david.tessel.ui.components.Group
import dev.david.tessel.ui.components.NavRow
import dev.david.tessel.ui.components.Segmented
import dev.david.tessel.ui.components.SecondaryButton
import dev.david.tessel.ui.components.Text
import dev.david.tessel.ui.components.ToggleRow
import dev.david.tessel.ui.components.focusRing
import dev.david.tessel.ui.theme.Space
import dev.david.tessel.ui.theme.Theme
import dev.david.tessel.ui.theme.Type

@Composable
fun SettingsScreen(
    settings: Settings,
    updater: Updater,
    inRun: Boolean,
    onChange: ((Settings) -> Settings) -> Unit,
    onBack: () -> Unit,
    onTutorial: () -> Unit = {},
    onDev: () -> Unit = {},
    onUnlockDev: () -> Unit = {},
    onEditBreak: () -> Unit = {},
    fromProfile:Boolean=false,
    onAdPrivacy:()->Unit={},
    adDiagnostic:String="",onTestAd:()->Unit={},
    updateWhenIdle: Boolean = !inRun,
) {
    val c = Theme.colors
    val editing = androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (editing.value) {
        BattleLayoutEditor(settings.battleLayout,{ layout -> onChange { it.copy(battleLayout=layout) }; editing.value=false },{editing.value=false},settings.stickSize.radiusDp)
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(c.ground)
            .windowInsetsPadding(WindowInsets.displayCutout),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = Space.x4),
        ) {
            BackButton(if (inRun) "Paused" else if(fromProfile)"Profile" else "Home", onBack, Modifier.align(Alignment.CenterStart))
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Space.x6),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(top = Space.x2),
                verticalArrangement = Arrangement.spacedBy(Space.x6),
            ) {
                Group("Appearance") {
                    MenuThemePicker(settings.menuTheme, { theme -> onChange { it.copy(menuTheme = theme) } })
                }
                Group("Performance") {
                    Column(Modifier.padding(horizontal=Space.x4,vertical=Space.x3),verticalArrangement=Arrangement.spacedBy(Space.x2)){
                        Text("Quick preset",Type.body,c.ink)
                        val selected=PerformancePreset.entries.indexOfFirst{it.matches(settings)}
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            for(preset in PerformancePreset.entries)
                                SecondaryButton(preset.label,{onChange{preset.apply(it)}},Modifier.weight(1f),tint=if(preset.ordinal==selected)c.accent else c.ink)
                        }
                        if(selected<0)Text("Custom settings",Type.caption,c.accent)
                        Text(when(selected){0->"30 FPS target, light effects, no vibration or menu audio.";1->"60 FPS target, reduced debris and shot vibration off.";2->"Display-native frame rate, full effects and feedback.";else->"Your own combination of graphics and feedback."},Type.footnote,c.ink2)
                        Text("Frame-rate target",Type.body,c.ink)
                        Segmented(FpsLimit.entries.map{it.label},settings.fpsLimit.ordinal,{i->onChange{it.copy(fpsLimit=FpsLimit.entries[i])}})
                        Text("Visual effects",Type.body,c.ink)
                        Segmented(EffectsQuality.entries.map{it.label},settings.effectsQuality.ordinal,{i->onChange{it.copy(effectsQuality=EffectsQuality.entries[i])}})
                        ToggleRow("Shiny particles",settings.cosmeticParticles,{v->onChange{it.copy(cosmeticParticles=v)}},
                            detail="Decorative equipment effects. Combat cues stay visible.")
                        Text("Display-native uses the refresh rate the phone permits. Combat, hitboxes, enemy counts and multiplayer simulation stay the same.",Type.footnote,c.ink2)
                    }
                }
                Group("Controls") {
                    NavRow("Customize battle layout",{editing.value=true})
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3)) {
                        Text("Stick size", Type.body, c.ink)
                        Spacer(Modifier.height(Space.x2))
                        Segmented(
                            options = StickSize.entries.map { it.label },
                            selected = settings.stickSize.ordinal,
                            onSelect = { i -> onChange { it.copy(stickSize = StickSize.entries[i]) } },
                        )
                    }
                    Divider()
                    ToggleRow("Follow thumb",settings.followStick,{v->onChange{it.copy(followStick=v)}},
                        detail="Move the stick base when your thumb travels beyond its edge.")
                    Divider()
                    ToggleRow(
                        "Left-handed",
                        settings.leftHanded,
                        { v -> onChange { it.copy(leftHanded = v) } },
                        detail = "Aim with the left thumb, move with the right.",
                    )
                }

                Group("Sound") {
                    if(dev.david.tessel.BuildConfig.DEBUG){
                        ToggleRow("Rewarded test continues",settings.rewardedContinues,{v->onChange{it.copy(rewardedContinues=v)}},detail="Optional after campaign defeat. Uses a Google test ad.")
                        Text(adDiagnostic,Type.footnote,c.ink2)
                        SecondaryButton("Try test ad · diagnostic",onTestAd)
                        if(settings.rewardedContinues)SecondaryButton("Ad privacy choices",onAdPrivacy)
                    }
                    ToggleRow("Sound effects", settings.sound, { v -> onChange { it.copy(sound = v) } }, detail = "Original layered combat and reward sounds.")
                    ToggleRow("Screen shake", settings.screenShake, { v -> onChange { it.copy(screenShake = v) } },
                        detail = "Brief movement on impacts and boss defeats.")
                    Divider()
                    ToggleRow("Menu sounds", settings.menuSounds, { v -> onChange { it.copy(menuSounds = v) } }, enabled = settings.sound)
                    Divider()
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3)) {
                        Text("Master volume · ${settings.soundVolume}%", Type.body,c.ink)
                        val volumes = listOf(25,50,75,100)
                        Segmented(volumes.map { "$it%" }, volumes.indexOf(settings.soundVolume).coerceAtLeast(0), { i -> onChange { it.copy(soundVolume=volumes[i]) } })
                    }
                }

                Group("Vibration") {
                    ToggleRow("Vibration", settings.vibration, { v -> onChange { it.copy(vibration = v) } })
                    Divider()
                    ToggleRow(
                        "Tick on every shot",
                        settings.shotVibration,
                        { v -> onChange { it.copy(shotVibration = v) } },
                        detail = "A light tap while you fire.",
                        enabled = settings.vibration,
                    )
                }

                Group("Display") {
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3)) {
                        Text("Camera zoom", Type.body, c.ink)
                        Text("Full arena is solo-only; multiplayer follows your own tank.", Type.footnote, c.ink2)
                        Segmented(listOf("Full arena", "Closer", "Close"), listOf(1f, 1.60f, 1.85f).indexOf(settings.cameraZoom).coerceAtLeast(0), { i -> onChange { it.copy(cameraZoom = listOf(1f, 1.60f, 1.85f)[i]) } })
                    }
                    Divider()
                    ToggleRow(
                        "Performance readout",
                        settings.showStats,
                        { v -> onChange { it.copy(showStats = v) } },
                        detail = "Frame time and enemy count along the bottom edge.",
                    )
                    Divider()
                    ToggleRow(
                        "Connection readout",
                        settings.showLink,
                        { v -> onChange { it.copy(showLink = v) } },
                        detail = "In co-op: how the phones are linked and the round trip, top right. Green is quick, amber is noticeable, red is slow.",
                    )
                }

                Group(
                    "Break Reminders",
                    footer = if (settings.breakEvery == 0) {
                        "A card pauses the game now and then and suggests a break. In a team it pauses everyone."
                    } else {
                        "After ${settings.breakEvery} minutes of play a card pauses the game. You can save and stop, or keep going. In a team it pauses everyone."
                    },
                ) {
                    ActionRow("Remind Every", if (settings.breakEvery == 0) "Off" else "${settings.breakEvery} min", onEditBreak)
                }

                Group("Help") {
                    ActionRow(
                        "How to Play",
                        if (inRun) "Not during a run" else null,
                        if (inRun) null else onTutorial,
                    )
                }

                Updates(updater, updateWhenIdle)
                if(dev.david.tessel.BuildConfig.DEBUG){
                    Group("Developer",footer="Test builds only. Sandbox runs never earn permanent rewards."){
                        ToggleRow("Developer mode",settings.devUnlocked,{v->onChange{it.copy(devUnlocked=v,dev=if(v)it.dev else dev.david.tessel.platform.store.Dev())}})
                        if(settings.devUnlocked)NavRow("Developer Options",onDev)
                    }
                }
                Group(
                    "Credits",
                    footer = "Built with Android, Jetpack Compose (Apache License 2.0) and Google's Nearby Connections for finding nearby phones. " +
                        "Every enemy, boss, shape and icon in the game is original and drawn in code.",
                ) {
                    Column(Modifier.padding(horizontal = Space.x4, vertical = Space.x3), verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                        Text("Tessel", Type.headline, c.ink)
                        Text("Kirigito Studios feat. PEKEKO", Type.headline, c.accent)
                        Text("Developed together by Kirigito Studios and PEKEKO.", Type.footnote, c.ink2)
                        Text("Special thanks to David Steenvoorden for the original idea and prototype.", Type.body, c.ink2)
                        Text("Original prototype built together with Claude Code.", Type.footnote, c.ink2)
                    }
                }
                Spacer(Modifier.height(Space.x4))
            }
        }
    }
}

@Composable
internal fun MenuThemePicker(selected: MenuTheme, onSelect: (MenuTheme) -> Unit, modifier: Modifier = Modifier) {
    val c = Theme.colors
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier.fillMaxWidth().selectableGroup().padding(8.dp).testTag("menu-theme-picker"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MenuTheme.entries.chunked(2).forEach { choices ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                choices.forEach { theme ->
                    val active = theme == selected
                    val source = remember { MutableInteractionSource() }
                    Row(
                        Modifier.weight(1f).heightIn(min = 45.dp).clip(shape)
                            .background(if (active) c.pill else c.surface)
                            .border(1.dp, if (active) c.accent else c.line, shape)
                            .focusRing(source, 8.dp)
                            .selectable(selected = active, interactionSource = source, indication = null,
                                role = Role.RadioButton) { onSelect(theme) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("menu-theme-${theme.name.lowercase()}"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Box(Modifier.size(18.dp, 4.dp).clip(shape).background(Color(theme.accent)))
                            Box(Modifier.size(18.dp, 4.dp).clip(shape).background(Color(theme.primary)))
                        }
                        FitText(theme.label, 14f, if (active) c.accent else c.ink, bold = active, maxLines = 2)
                    }
                }
                if (choices.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Updates(updater: Updater, updateWhenIdle: Boolean) {
    if (!updater.updatesEnabled) {
        Group("About TESSEL") { InfoRow("Version", updater.installed) }
        return
    }

    val channel by updater.channel.collectAsState()
    val state by updater.state.collectAsState()
    val ready = updateWhenIdle && (state == UpdateState.Idle || state == UpdateState.UpToDate)
    Group("Updates", footer = if (updateWhenIdle) null else "Return to the home menu to check for updates.") {
        InfoRow("Version", "${updater.installed} · Build ${updater.installedCode}")
        Divider()
        if (ready) Segmented(UpdateChannel.entries.map { it.label }, channel.ordinal, {
            updater.selectChannel(UpdateChannel.entries[it])
        }, Modifier.padding(Space.x3))
        else InfoRow("Channel", channel.label)
        ActionRow("Check for Updates", null, if (ready) updater::check else null)
    }
}
@Composable
private fun InfoRow(title: String, value: String, onTap: (() -> Unit)? = null) {
    val c = Theme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(if (onTap == null) Modifier else Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onTap() })
            .padding(horizontal = Space.x4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Type.body, c.ink, Modifier.weight(1f))
        Text(value, Type.body.merge(Type.numbers), c.ink2)
    }
}

/** A row that does something right here, rather than leading to another screen. */
@Composable
private fun ActionRow(title: String, value: String?, onClick: (() -> Unit)?) {
    val c = Theme.colors
    val source = remember { MutableInteractionSource() }
    val enabled = onClick != null
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .focusRing(source, corner = 0.dp)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { onClick?.invoke() }
            .padding(horizontal = Space.x4),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Type.body, if (enabled) c.ink else c.ink3, Modifier.weight(1f))
        if (value != null) Text(value, Type.body.merge(Type.numbers), c.ink2)
    }
}
