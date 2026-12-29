# Keep your 3D Yuna as the main character

Two changes, both in `app/src/main/java/com/example/viewmodel/YunaViewModel.kt`.
Tap inside the file and use search to find each line.

## 1. Load her when the app starts

**Find this line:**

```kotlin
    fun loadVrmFileFromUri(uri: Uri) {
```

**Paste this just ABOVE it:**

```kotlin
    // Bring back the saved 3D model every time the app starts
    init {
        viewModelScope.launch {
            val data = withContext(Dispatchers.IO) {
                val file = java.io.File(getApplication<Application>().filesDir, "yuna.vrm")
                if (file.exists()) {
                    runCatching { Base64.encodeToString(file.readBytes(), Base64.NO_WRAP) }.getOrNull()
                } else {
                    null
                }
            } ?: return@launch
            _uiState.update { state ->
                state.copy(
                    vrmState = state.vrmState.copy(
                        useVrmMode = true,
                        statusMessage = "Loading your 3D Yuna…",
                        pendingCommand = VrmBridgeCommand.LoadVrm(
                            fileName = "yuna.vrm",
                            base64 = data,
                            seq = commandSeq.incrementAndGet()
                        )
                    )
                )
            }
        }
    }
```

## 2. Save her when you pick the file

**Find this:**

```kotlin
                showSnack("Please pick a .vrm model file.")
                return@launch
            }
```

**Replace it with this:**

```kotlin
                showSnack("Please pick a .vrm model file.")
                return@launch
            }
            // Keep a copy inside the app so she stays after a restart
            withContext(Dispatchers.IO) {
                runCatching {
                    java.io.File(getApplication<Application>().filesDir, "yuna.vrm")
                        .writeBytes(Base64.decode(base64, Base64.NO_WRAP))
                }
            }
```

## Then

Build and install, load your `.vrm` once, close the app fully and open it again. She should still be there.
