# PcSmartPointer: notes for agents

- Never run `m`/`lunch`/soong here. Static checks only (xmllint); no tests in this project.
- The trigger lives in SystemUI (frameworks/base `pc`, `contextualcursor/ContextualCursorLauncher.kt`):
  the action `org.lineageos.pcsmartpointer.action.TRIGGER` and the `EXTRA_*` names in `TriggerReceiver`
  must match it, and so must the `pc_smart_pointer_*` keys in `PointerSettings`.
- The contextual search package is set by device/pc/pc_x86_64 `editions/PcSmartPointerFrameworkOverlay`
  (microG edition only). The app is in both editions: `Edition` reads that config, and in the Google apps
  edition `EditionReceiver` disables `SettingsActivity` and `TriggerReceiver` ignores the trigger.
- The area tool (`region/`, #732) works in both editions. Its shortcut comes from frameworks
  `KeyGestureController` (`KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA = 1010`, Meta+Shift+S): the action
  `org.lineageos.pcsmartpointer.action.CAPTURE_REGION`, the component `.region.RegionCaptureReceiver` and
  `EXTRA_DISPLAY_ID` must match it (README, "the frameworks contract"). Capture first, window after.
- Privileged permissions (signature|privileged) need a line in `etc/privapp-permissions-pcsmartpointer.xml`
  even with the platform certificate, or the boot fails in enforce mode.
- Tables over if/else (`ActionCatalog.BY_KIND`, `TargetFinder.KIND_RULES`, `AssistantFactory.BACKENDS`,
  `SelectionView.TOUCH_HANDLERS`, `ScreenSources.BY_ACTION`). Names start with an English verb or prefix.
- UI text: pt-BR in `res/values-pt`, English in `res/values`; what happened and what to do, no em dash,
  no design explanations.
- Commits: no AI attribution lines.
