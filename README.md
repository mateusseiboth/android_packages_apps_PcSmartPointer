# Smart pointer (PcSmartPointer)

Act on what is under the mouse pointer: shake the pointer, or press Meta+G (or any key bound to
"Contextual cursor" in Settings, Keyboard shortcuts), and the screen freezes and dims. Click what you want,
or drag over an area, and pick an action:

| Picked | Actions |
|---|---|
| Text | Copy, Search, Translate, Define, Share, and every app that offers to work on selected text |
| Link | Open, Copy link, Share, Copy (its text) |
| Image or area | Copy, Copy text (when PcViewer is installed), Search image, Save (Pictures/Smart pointer), Share |
| File the app in front has open | Open with, Share, Copy |
| Several things | Copy all, Share |
| Anything, with an assistant set | Ask (up to three suggestions, a prompt, the answer) |

Up to 10 things at once. Esc, the same shake or shortcut again, or a click on nothing closes it.
Search and Copy text show only when an installed app takes them. Translate and Define always show for
text: with no app for them they open Google Translate or Wiktionary (in the device language) in the browser.

It is the open counterpart of the Googlebook's Magic Pointer, without Google and without needing an AI.
The assistant is optional and pluggable (see below); with none, every other action works.

**Off by default.** Turn it on with Smart pointer in the Mouse and the Touchpad settings (or in this app's
screen, `org.lineageos.pcsmartpointer.action.SETTINGS`). The pointer is microG edition only: the Google apps
edition has Google's own Magic Pointer (Gemini add-on), so there the app hides the pointer's settings and
ignores its trigger (see Editions). The area tool below works in both editions.

## Select an area (#732)

Press **Meta+Shift+S** (or the **Select area** Quick Settings tile, once added) and the screen freezes and
dims, over anything on it: Android apps and Linux windows. Drag over an area; a new drag replaces it. The bar
offers, for the area:

| Action | What it does |
|---|---|
| Copy | The picture on the clipboard, paste it with Ctrl+V. The clipboard keeps it in Pictures/Smart pointer/Clipboard (the 10 newest). |
| Copy text | Opens the picture in PcViewer's Select text (offline text recognition). Shows only where PcViewer is installed. |
| Search image | Google Lens where an app has it, else Google image search in the browser (see below). |
| Save | A PNG in Pictures/Smart pointer. |
| Share | The share sheet, for any app that takes a picture (including image search apps). |
| Ask | Only with an assistant set in Smart pointer settings. |

Esc, the shortcut again, or a click outside the area closes it. Protected windows come out black. The
shortcut is always there and runs nothing in the background; the tile is not a default tile.

### Per edition

| | microG edition | Google apps edition |
|---|---|---|
| Search image | No Lens: the picture goes to the clipboard and `https://images.google.com/` opens in the default browser; Ctrl+V there searches it | The Google app's Lens share screen opens on the picture (`ACTION_SEND image/png`, the Google app's activity with "lens" in its class name; the Google Lens app too if installed) |
| Copy text | PcViewer Select text (asks once to download about 6 MB of language files) | Not shown: the edition has Google's viewer instead of PcViewer. Lens (Search image) has its own Text and Copy |

Nothing is uploaded by this app: on the microG edition the person pastes the picture into the page.

### The clipboard

A copied picture (Copy, and Search image without Lens) is a PNG in MediaStore, Pictures/Smart
pointer/Clipboard, and the clip holds its uri with the person's user in it (`content://10@media/...`).
SystemUI shows the clipboard preview from user 0: it cannot open this app's cache FileProvider in the
person's user (the preview stayed empty and a click on it crashed SystemUI), while MediaStore items it opens
and hands to the editor, as with screenshots. Only the 10 newest copies stay. Share, Copy text and Lens still
get the cache FileProvider. The clip is set half a second after the window closes (`ClipboardWriter`), once
the app below has the focus back, so apps watching the clipboard see it; a file's uri is set at once, while
this app still holds its grant.

### How it works

```
Meta+Shift+S                   frameworks KeyGestureController (KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA)
        |                      broadcast to region/RegionCaptureReceiver in the current user
        v                      (or the tile: region/RegionTileService closes the shade first)
RegionCapture                  IWindowManager.captureDisplay (READ_FRAME_BUFFER, platform certificate),
        |                      mouse pointer left out, BEFORE any window of ours is on screen
        v
PointerActivity                full screen on that display, no animation; ScreenSources picks the area
                               tool's picture (SnapshotStore) instead of the contextual search extras;
                               SelectionView in single area mode; ActionCatalog's image actions
```

The contextual search service is not used for the area tool: the Google apps edition gives it to the Google
app. Capturing first and opening after is what the service does too; a window opened before the picture
would be in it.

### Keyboard shortcut: the frameworks contract

The shortcut lives in frameworks/base (another area); this app only receives it. The gesture value is kept
in `KeyGestureController`, not in `KeyGestureEvent`, so framework.jar does not change (as the performance
overlay's Shift+F12, 1009).

| What | Value |
|---|---|
| Gesture | `static final int KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA = 1010;` in `KeyGestureController` |
| Keys | Meta+Shift+S (`KeyEvent.KEYCODE_S`, `META_META_ON \| META_SHIFT_ON`), `allowCaptureByFocusedWindow = true` like Meta+S. Free: Meta+S is the screenshot, Meta+Ctrl+S AOSP's partial screenshot, Meta+Alt+S select to speak |
| Intent | action `org.lineageos.pcsmartpointer.action.CAPTURE_REGION`, component `org.lineageos.pcsmartpointer/.region.RegionCaptureReceiver`, `FLAG_RECEIVER_FOREGROUND` |
| Extra | `org.lineageos.pcsmartpointer.extra.DISPLAY_ID` (int): the key event's display; missing or -1 means the default display |
| Send | `mContext.sendBroadcastAsUser(intent, UserHandle.CURRENT)`; the receiver requires the sender to hold `STATUS_BAR_SERVICE` |
| On | `ACTION_GESTURE_COMPLETE` only |

`InputGestureManager` (system shortcuts, next to Shift+F12):

```java
// PC (#732): Meta+Shift+S selects an area of the screen (Smart pointer's area tool), as Win+Shift+S on
// Windows. Meta+S stays the full screenshot and Meta+Ctrl+S AOSP's partial one.
systemShortcuts.add(
        createKeyGesture(
                KeyEvent.KEYCODE_S,
                KeyEvent.META_META_ON | KeyEvent.META_SHIFT_ON,
                KeyGestureController.KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA,
                /* allowCaptureByFocusedWindow = */true
        ));
```

`KeyGestureController`: the value in `initKeyGestures()`'s list, a `case` in `LocalKeyGestureEventHandler`
(`if (complete) selectScreenArea(event.getDisplayId());`), and:

```java
// PC (#732): Meta+Shift+S, the area tool of Smart pointer (packages/apps/PcSmartPointer). Kept here,
// not in KeyGestureEvent, so the gesture needs no change of framework.jar; SystemUI's shortcut list
// (InputGestureMaps) uses the same value.
static final int KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA = 1010;
private static final String SMART_POINTER_PACKAGE = "org.lineageos.pcsmartpointer";
private static final String SMART_POINTER_ACTION_CAPTURE_REGION =
        SMART_POINTER_PACKAGE + ".action.CAPTURE_REGION";
private static final String SMART_POINTER_REGION_RECEIVER =
        SMART_POINTER_PACKAGE + ".region.RegionCaptureReceiver";
private static final String SMART_POINTER_EXTRA_DISPLAY_ID = SMART_POINTER_PACKAGE + ".extra.DISPLAY_ID";

/** Opens Smart pointer's area tool on the display the keys were pressed on, for the current user. */
private void selectScreenArea(int displayId) {
    final Intent intent = new Intent(SMART_POINTER_ACTION_CAPTURE_REGION)
            .setComponent(new ComponentName(SMART_POINTER_PACKAGE, SMART_POINTER_REGION_RECEIVER))
            .putExtra(SMART_POINTER_EXTRA_DISPLAY_ID, displayId)
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
    mContext.sendBroadcastAsUser(intent, UserHandle.CURRENT);
}
```

SystemUI `InputGestureMaps.kt`: `private const val KEY_GESTURE_TYPE_PC_SELECT_SCREEN_AREA = 1010`, mapped to
`System`, `R.string.shortcut_helper_category_system_controls` and a new string
`group_system_select_screen_area` ("Select an area of the screen"; pt-BR and pt "Selecionar uma área da
tela").

## Editions

The app is in both editions (device/pc/pc_x86_64 `addons/make_addon.py` no longer hides it). `Edition`
tells them apart by `config_defaultContextualSearchPackageName`: this app in the microG edition (its overlay,
`editions/PcSmartPointerFrameworkOverlay`), the Google app in the Google apps edition. In the Google apps
edition `EditionReceiver` (at boot and after an update, per user) disables `SettingsActivity`, so Settings
does not show Smart pointer next to Google's Magic Pointer, and `TriggerReceiver` ignores the trigger.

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

## Copy text (text in an image)

The action opens the picture in PcViewer's Select text (`org.lineageos.pcviewer.action.SELECT_TEXT`, the
`image/png` content uri in the data). The first time, the viewer offers to download its language files
(about 6 MB); nothing is downloaded without the person's yes.

## Checking

No Android build in this repo by hand. Static checks only: `xmllint --noout` on the XML. A Kotlin
typecheck like PcClipboard's `tools/typecheck.sh` is the next step once compiling is allowed again.

## License

Apache 2.0 (LICENSE).
