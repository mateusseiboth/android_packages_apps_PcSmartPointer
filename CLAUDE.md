# PcSmartPointer: notes for agents

- Never run `m`/`lunch`/soong here. Static checks only (xmllint); no tests in this project.
- The trigger lives in SystemUI (frameworks/base `pc`, `contextualcursor/ContextualCursorLauncher.kt`):
  the action `org.lineageos.pcsmartpointer.action.TRIGGER` and the `EXTRA_*` names in `TriggerReceiver`
  must match it, and so must the `pc_smart_pointer_*` keys in `PointerSettings`.
- The contextual search package is set by device/pc/pc_x86_64 `editions/PcSmartPointerFrameworkOverlay`
  (microG edition only); the Google apps edition hides this app (`addons/make_addon.py`,
  `SMART_POINTER_PATHS`).
- Tables over if/else (`ActionCatalog.BY_KIND`, `TargetFinder.KIND_RULES`, `AssistantFactory.BACKENDS`,
  `SelectionView.TOUCH_HANDLERS`). Names start with an English verb or prefix.
- UI text: pt-BR in `res/values-pt`, English in `res/values`; what happened and what to do, no em dash,
  no design explanations.
- Commits: no AI attribution lines.
