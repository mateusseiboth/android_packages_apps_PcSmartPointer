# Smart pointer (PcSmartPointer)

Act on what is under the mouse pointer: shake the pointer, or press Meta+G (or any key bound to
"Contextual cursor" in Settings, Keyboard shortcuts), and the screen freezes and dims. Click what you want,
or drag over an area, and pick an action:

| Picked | Actions |
|---|---|
| Text | Copy, Search, Translate, Define, Share, and every app that offers to work on selected text |
| Link | Open, Copy link, Share, Copy (its text) |
| Image or area | Copy, Save (Pictures/Smart pointer), Share, Text in image (when PcViewer is installed) |
| File the app in front has open | Open with, Share, Copy |
| Several things | Copy all, Share |
| Anything, with an assistant set | Ask (up to three suggestions, a prompt, the answer) |

Up to 10 things at once. Esc, the same shake or shortcut again, or a click on nothing closes it.
Search and Text in image show only when an installed app takes them. Translate and Define always show for
text: with no app for them they open Google Translate or Wiktionary (in the device language) in the browser.

It is the open counterpart of the Googlebook's Magic Pointer, without Google and without needing an AI.
The assistant is optional and pluggable (see below); with none, every other action works.

**Off by default.** Turn it on with Smart pointer in the Mouse and the Touchpad settings (or in this app's
screen, `org.lineageos.pcsmartpointer.action.SETTINGS`). microG edition only: the Google apps edition hides
this app and has Google's own Magic Pointer.

## How it works

```
mouse shake / Meta+G           SystemUI (frameworks/base, contextualcursor/): AOSP's shake detector and
        |                      key gesture, gated on pc_smart_pointer_enabled; Google's pointer wins if
        v                      installed, else an explicit broadcast to us in the person's user
TriggerReceiver                ContextualSearchManager.startContextualSearch(config: display, pointer)
        |
        v
ContextualSearchManagerService screenshot (as system, FLAG_SECURE aware) + AssistStructure of the visible
        |                      windows, launches config_defaultContextualSearchPackageName (us, set by the
        v                      microG edition's overlay in device/pc/pc_x86_64 editions/)
PointerActivity                SelectionView (frozen screen, hover, click, drag) + ActionPanel
        |
ActionCatalog (kind -> actions)   AssistantFactory (none | OpenAI compatible endpoint)
```

- Why the contextual search service: it is AOSP's way to give one privileged app the screenshot and the
  windows' text, with the "Use text from screen" setting and protected windows honoured. No accessibility
  service is involved (an enabled one slows Chromium and some banking apps refuse to run with it).
- Why a broadcast from SystemUI: in HSUM SystemUI is in the headless system user, and the service opens the
  activity in the caller's user; TriggerReceiver runs in the person's user.
- Targets come from the windows' view trees (`TargetFinder`): links (`<a>` or a URL as the text), images
  (image views, `<img>`), text; the smallest one under the pointer is outlined. An area is the screenshot
  cropped.

## Settings (Settings.Secure, per person; SystemUI reads them)

| Key | Default | Meaning |
|---|---|---|
| `pc_smart_pointer_enabled` | 0 | The feature |
| `pc_smart_pointer_shake` | 1 | Open by shaking the pointer (once the feature is on) |
| `pc_smart_pointer_shake_sensitivity` | 1 | 0 low, 1 medium (AOSP's thresholds), 2 high |

The assistant (backend, address, model, send pictures) is in the app's own preferences.

## Assistant backends

`AssistantBackend` with `suggest` and `ask`; `AssistantFactory` picks one by name.

- `none` (default): no Ask button.
- `openai`: any server with the OpenAI chat completions protocol, for example llama.cpp's `llama-server`,
  Ollama (`http://127.0.0.1:11434/v1`), LocalAI or LM Studio, on this computer or the network. The address
  is the part before `/chat/completions`. Pictures are sent (as PNG, at most 1024 px) only when allowed.

A new backend is one class and one line in `AssistantFactory`.

## Text in image

The action opens the picture in PcViewer's Select text (`org.lineageos.pcviewer.action.SELECT_TEXT`, the
`image/png` content uri in the data). The first time, the viewer offers to download its language files
(about 6 MB); nothing is downloaded without the person's yes.

## Checking

No Android build in this repo by hand. Static checks only: `xmllint --noout` on the XML. A Kotlin
typecheck like PcClipboard's `tools/typecheck.sh` is the next step once compiling is allowed again.

## License

Apache 2.0 (LICENSE).
