// Generated from PlayerUiConfig.java; see tools/sync-contract.mjs.
export const contract = {
  "source": "android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/player_ui/PlayerUiConfig.java",
  "base": "b4cd8f7342f40135e33b79d59a694436693b8624",
  "MAIN": [
    "minimize",
    "settings",
    "captions",
    "play",
    "time",
    "space",
    "quality",
    "fullscreen",
    "back10",
    "forward10",
    "speed",
    "volume",
    "mode",
    "pip",
    "background",
    "transcript",
    "recovery",
    "general",
    "ttsMute",
    "share",
    "comments",
    "related",
    "series",
    "author",
    "subtitleApi",
    "textRules"
  ],
  "MINI": [
    "play",
    "close",
    "expand",
    "back10",
    "forward10"
  ],
  "ACTIONS": [
    "minimize",
    "settings",
    "captions",
    "play",
    "quality",
    "fullscreen",
    "fullscreenMenu",
    "back10",
    "forward10",
    "speed",
    "volume",
    "mode",
    "pip",
    "background",
    "transcript",
    "recovery",
    "general",
    "ttsMute",
    "share",
    "close",
    "expand",
    "controls",
    "comments",
    "related",
    "series",
    "author",
    "subtitleApi",
    "textRules"
  ],
  "CHAIN": [
    "captions",
    "back10",
    "forward10",
    "ttsMute",
    "controls"
  ],
  "CONDITIONS": [
    "always",
    "ready",
    "playing",
    "paused",
    "video",
    "captions"
  ],
  "PROTECTED": [
    "settings",
    "play",
    "close",
    "time",
    "space",
    "quality"
  ],
  "DEFAULT": {
    "version": 1,
    "profiles": {
      "portrait": {
        "left": [
          "minimize"
        ],
        "right": [
          "captions",
          "settings"
        ],
        "bottom": [
          "play",
          "time",
          "space",
          "quality",
          "fullscreen"
        ]
      },
      "fullscreen": {
        "left": [
          "minimize"
        ],
        "right": [
          "captions",
          "settings"
        ],
        "bottom": [
          "play",
          "time",
          "space",
          "quality",
          "fullscreen"
        ]
      },
      "mini": {
        "bottom": [
          "play",
          "close"
        ]
      },
      "floating": {
        "bottom": [
          "play",
          "close"
        ]
      }
    },
    "buttons": {},
    "gesture": {
      "tap": [
        "controls"
      ],
      "doubleLeft": [
        "back10"
      ],
      "doubleRight": [
        "forward10"
      ],
      "doubleCenter": [
        "play"
      ],
      "hold": true,
      "swipe": true,
      "pinch": true
    },
    "fadeMs": 150,
    "hideMs": 4000,
    "buttonDp": 44
  }
};
