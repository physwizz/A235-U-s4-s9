package com.projectzest.site

// Generated from hub.js (the website's "ProjectZesT Settings" page).
data class HubRow(val title: String, val desc: String, val value: String)
data class HubGroup(val header: String, val rows: List<HubRow>)
data class HubPanel(val key: String, val title: String, val groups: List<HubGroup>)

val FEATURE_EMOJI_FLAGSHIP = listOf("📱", "🎞️", "💾", "🖼️", "🫧", "🕘", "☀️", "✨", "🧽", "✂️", "👥", "🧹", "💬", "🔤", "🌞", "🔢", "🎧", "🛠️", "📞")
val FEATURE_EMOJI_EXCLUSIVE = listOf("🏠", "🌋", "🔑", "✅", "🙈", "🧑‍💻", "⏬", "📦", "🔒", "📷", "☁️", "🎮", "🗑️", "🏝️", "🎚️", "📶", "🧼", "🎛️", "🆔")

val HUB_PANELS: List<HubPanel> = listOf(
    HubPanel("dynamic", "Dynamic Island", listOf(
        HubGroup("", listOf(
            HubRow("Enable Dynamic Island", "Turn off to restore the standard status bar.", ""),
        )),
        HubGroup("Settings", listOf(
            HubRow("Display and motion", "Card header, waveform, haptics, timings", ""),
            HubRow("Animation", "New smooth motion or the legacy one", ""),
            HubRow("Island position and size", "Move and resize the island, set the camera hole", ""),
            HubRow("Notification cards", "Banners, progress, codes, calls", ""),
            HubRow("System events", "Charging, sound mode, Bluetooth, privacy", ""),
            HubRow("Apps", "Blacklist · 0 apps", ""),
            HubRow("Rules", "Delivery, ride and route cards, languages", ""),
        )),
        HubGroup("About", listOf(
            HubRow("Version", "Dynamic Island 0.1.11-dev11 · native ROM", ""),
            HubRow("Made by", "sampple-korea (github.com/sampple-korea/dynamicisland)", ""),
        )),
    )),
    HubPanel("control", "Control Center", listOf(
        HubGroup("", listOf(
            HubRow("Control Center", "", ""),
        )),
        HubGroup("", listOf(
            HubRow("SF Pro Font", "", "Not Chosen"),
            HubRow("Backdrop and Glass", "", "System Blur"),
            HubRow("Control Apps", "", ""),
            HubRow("iOS open animation", "", ""),
            HubRow("About", "", "2.24"),
        )),
    )),
    HubPanel("anim", "iOneUi Animations", listOf(
        HubGroup("", listOf(
            HubRow("Enable iOneUi Animations", "Master switch for all iOneUi launcher and unlock animations", ""),
            HubRow("Genie App Transition", "Fluid iOS-style Genie open and close deformation", ""),
            HubRow("Unlock Icon Fly-In", "Staggered home screen icon fly-in on unlock", ""),
            HubRow("App Unlock Zoom", "Smooth zoom-in transition when unlocking into an app", ""),
            HubRow("Home Icon Animation", "Scale and motion curve for home screen icons during transitions", ""),
            HubRow("Wallpaper Zoom Sync", "Synchronized wallpaper zoom during app open and close", ""),
            HubRow("No-Target Close Animation", "Smooth fade and scale when closing apps without a home icon", ""),
            HubRow("Frame Pacing & Smoothness", "Adaptive frame pacing and spring coalescing", ""),
            HubRow("Ba31k Spring Physics", "Alternative high-bounce spring physics preset", ""),
        )),
    )),
    HubPanel("camera", "Camera Feature", listOf(
        HubGroup("", listOf(
            HubRow("Import camera-feature.xml", "Load a validated camera-feature.xml override for Samsung Camera.", ""),
            HubRow("Export camera-feature.xml", "Save the active runtime camera-feature.xml to a file.", ""),
            HubRow("Reset runtime override", "Return Samsung Camera to the ROM camera-feature.xml.", ""),
        )),
    )),
    HubPanel("hma", "App privacy (HMA)", listOf(
        HubGroup("", listOf(
            HubRow("Enable HMA protection", "", "Off"),
            HubRow("App to spoof", "0 selected", ""),
            HubRow("App to hide", "14 selected", ""),
            HubRow("Prevent Play Store update", "0 selected", ""),
            HubRow("Unknown Installed", "0 selected", ""),
        )),
        HubGroup("Activity launch protection", listOf(
            HubRow("Block launches of hidden apps", "", "On"),
            HubRow("Invert protection for selected apps", "0 selected", ""),
        )),
        HubGroup("Presets", listOf(
            HubRow("Application presets", "0 selected", ""),
            HubRow("Settings presets", "0 selected", ""),
        )),
        HubGroup("Compatibility and permissions", listOf(
            HubRow("Risky package protection", "", "On"),
            HubRow("Restrict Zygote permissions", "0 selected", ""),
        )),
        HubGroup("Backup and restore", listOf(
            HubRow("Back up HMA config", "Export the current HMA configuration as an HMA-OSS style JSON file.", ""),
            HubRow("Restore HMA config", "Import a UN1CA HMA backup or compatible HMA-OSS JSON file.", ""),
            HubRow("Enable live blur effect", "", ""),
            HubRow("Force peak refresh rate", "", ""),
            HubRow("Play boot sound effect", "", ""),
            HubRow("Allow application downgrade", "", ""),
            HubRow("Disable low target SDK block", "", ""),
            HubRow("Disable ASKS", "", ""),
            HubRow("Allow secure screenshot", "", ""),
            HubRow("Disable screen capture detection", "", ""),
            HubRow("Unlock higher FPS in games", "", ""),
            HubRow("Spoof hardware attestation", "", "Valid keybox"),
            HubRow("Import keybox XML file", "", ""),
            HubRow("Delete keybox data", "", ""),
            HubRow("Play Integrity Fix", "", "5 November 2026"),
            HubRow("Update Play Integrity Fix", "", ""),
            HubRow("Import custom PIF props from file", "", ""),
            HubRow("App privacy (HMA)", "App visibility, activity protection, settings presets and process permissions.", ""),
            HubRow("Dynamic Island", "Appearance, animation, position, notifications, apps and rules.", ""),
            HubRow("Control Center", "SF Pro font, backdrop & liquid glass, motion, control apps and language.", ""),
            HubRow("iOS 27 Status Bar Icons", "Customize iOS-style status bar, battery, Wi-Fi, and signal icons.", ""),
            HubRow("iOneUi Animations", "Configure Genie, app transition, wallpaper, and unlock animations.", ""),
            HubRow("Camera Feature", "Edit Samsung Camera feature flags and values.", ""),
            HubRow("Full Galaxy AI", "Enable or disable full Galaxy AI features (requires reboot).", ""),
            HubRow("System app manager", "Disable, enable, or uninstall system apps.", ""),
        )),
    )),
)
