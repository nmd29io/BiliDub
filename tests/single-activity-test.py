"""Static architecture/packaging contract; not a device lifecycle test."""
from pathlib import Path
import os, re, shutil, subprocess, sys, xml.etree.ElementTree as ET, zipfile
root=Path(__file__).resolve().parent.parent
app=root/'android-tts-bridge/app'
class SourceIndex:
    def __init__(self, root): self.root=root
    def __truediv__(self, name):
        matches=list(self.root.rglob(str(name)))
        assert len(matches)<=1, name
        return matches[0] if matches else self.root/name
java=SourceIndex(app/'src/main/java/io/nmd29/wvttsbridge')
main=(java/'MainActivity.java').read_text()
overlay=(java/'PlayerOverlay.java').read_text()
session=(java/'PlaybackSession.java').read_text()
manifest=ET.parse(app/'src/main/AndroidManifest.xml')
ns='{http://schemas.android.com/apk/res/android}'
activities={a.get(ns+'name'):a for a in manifest.findall('./application/activity')}
assert not any(x.endswith('NativeVideoActivity') for x in activities)
a=activities['io.nmd29.wvttsbridge.shell.MainActivity']
alias=manifest.find('./application/activity-alias')
assert alias.get(ns+'name')=='io.nmd29.wvttsbridge.MainActivity'
assert alias.get(ns+'targetActivity')==a.get(ns+'name') and alias.get(ns+'exported')=='true'
assert a.get(ns+'exported')=='false'
assert a.get(ns+'launchMode')=='singleTask' and a.get(ns+'supportsPictureInPicture')=='true'
assert {'screenSize','smallestScreenSize','screenLayout','orientation'} <= set(a.get(ns+'configChanges').split('|'))
assert main.count('new BrowsePanel(')==1 and 'new BrowsePanel(' not in overlay
assert main.count('setContentView(')==1 and 'setContentView(' not in overlay
assert 'shell.addView(browse.view)' not in overlay
assert 'extends Activity' not in overlay and 'MPV mpv' in session and 'MPV mpv' not in overlay
assert 'static final ScheduledThreadPoolExecutor SERIAL' in session
assert 'HistoryRecorder.afterPending' in session and 'historyRecorder.enqueue' in session
assert 'session.surfaceDestroyed(generation)' in overlay and 'detach()' in session
assert 'framePending.compareAndSet(false,true)' in session
assert 'browse.view.setLayoutParams' not in overlay and 'browse.view.setLayoutParams' not in main
assert 'qualityWorker.execute' in session and 'beginStartupRefresh' not in session
assert 'getApplicationContext()' in session and 'MainActivity' not in session
assert 'getPropertyDouble(' not in overlay and 'loadfile' not in overlay
assert 'NativeVideoActivity' not in (java/'PlaybackService.java').read_text()
assert 'NativeVideoActivity' not in (java/'MediaOpenCoordinator.java').read_text()
gradle=(root/'android-tts-bridge/app/build.gradle').read_text()
assert "applicationId 'io.nmd29.bilidub'" in gradle
version=re.search(r"(?m)^\s*versionName\s+'(\d+\.\d+\.\d+)'\s*$",gradle)
code=re.search(r"(?m)^\s*versionCode\s+(\d+)\s*$",gradle)
assert version and code and int(code.group(1))>0,"Invalid Gradle version"
if len(sys.argv)>1:
    # Validate actual manifest version rather than hard-coding the last release number.
    sdk=os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT')
    aapt2=shutil.which('aapt2') or (Path(sdk)/'build-tools/34.0.0/aapt2' if sdk else None)
    if aapt2:
        badging=subprocess.check_output([str(aapt2),'dump','badging',sys.argv[1]],text=True)
        package=next(line for line in badging.splitlines() if line.startswith('package:'))
        assert "name='io.nmd29.bilidub'" in package,package
        assert f"versionName='{version.group(1)}'" in package,package
        assert f"versionCode='{code.group(1)}'" in package,package
    else:
        print('SKIP APK manifest version verification: aapt2 unavailable')
    with zipfile.ZipFile(sys.argv[1]) as z:
        assert z.testzip() is None
        names=z.namelist()
        native=[n for n in names if n.startswith('lib/') or n.endswith(('.so','.onnx','.tflite'))]
        assert native==['lib/arm64-v8a/libbilidub_g2p.so'],native
        assert 'assets/viettiny-quickjs-sha256.txt' in names
        assert re.fullmatch(r'[0-9a-f]{64}',z.read('assets/viettiny-quickjs-sha256.txt').decode().strip())
        assert 'assets/viettiny/lexicon.txt.gz' not in names
        helper=z.read(native[0])
        assert helper[:4]==b'\x7fELF' and len(helper)<2*1024*1024 and b'Java_io_nmd29_wvttsbridge_PiperPhones_ipa' in helper
        assert b'onnxruntime' not in helper and b'GNU GENERAL PUBLIC LICENSE' in z.read('assets/espeak-ng-COPYING.txt')
        for n in ['classes.dex','AndroidManifest.xml','resources.arsc','assets/cacert.pem','okhttp3/internal/publicsuffix/publicsuffixes.gz','kotlin/kotlin.kotlin_builtins','META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory']:
            assert n in names,n
        assets=app/'src/main/assets'
        for f in sorted(assets.rglob('*')):
            if f.is_file():
                entry='assets/'+f.relative_to(assets).as_posix()
                assert z.read(entry)==f.read_bytes(),entry
print('PASS single player host, independent browse/overlay, serialized MPV owner and Base package contract')
service=(java/'PlaybackService.java').read_text()
assert 'new PlaybackSession(' in service and 'new PlaybackSession(' not in overlay
assert 'session.observe(listener)' in service and 'session.unobserve(listener)' in service
assert 'playerSessions.retainedId()' in main and 'player.onDestroy(!isFinishing()||player.retainOnAudioExit())' in main
assert 'session.observes(observer)' in overlay
assert any(s.get(ns+'name').endswith('.PlaybackService') and s.get(ns+'exported')=='false' for s in manifest.findall('./application/service'))
print('PASS service ownership, observer handoff, retained-session wiring')
assert 'progressGroup.addView(status)' not in overlay and 'root.addView(status,note)' in overlay
assert 'PictureControls.apply' in overlay and 'if(!presentation.showsVideo())' in session
assert 'watchDetails' not in overlay and 'panel.addView(progressRow' in overlay
assert 'mpv.command("loadfile",source.video,"replace")' in session and 'm.command("audio-add",selected.audio,"select")' in session
assert all(all((method+'(m,"'+key+'"') not in session for method in ('option','requiredOption')) for key in ('cache','cache-secs','cache-on-disk','cache-pause','demuxer-readahead-secs'))
assert 'MpvCacheBudget.forDevice(ram.totalMem,lowRam)' in session and 'if(budget.limited())' in session
assert 'option(m,"demuxer-max-bytes",budget.forwardMiB+"MiB")' in session and 'option(m,"demuxer-max-back-bytes",budget.backMiB+"MiB")' in session
assert 'getInt("mpvBufferMB",0)' not in session
assert 'Spinner videoCache=' not in (java/'CacheOptions.java').read_text()
assert 'for(int qn:new int[]{80,64,32,16})' not in overlay
assert 'qualities=StreamQuality.merge(qualities,fresh)' not in session and 'source.refreshMedia(media,StreamQuality.AUTO)' in session
assert 'requiredOption(m,"curl-enabled","no")' in session and 'curl-max-request-size' not in session
assert 'requiredOption(m,"stream-lavf-o","initial_request_size=1048576,request_size=1048576,multiple_requests=1,short_seek_size=1048576,reconnect=0")' in session
assert 'requiredOption(m,"http-header-fields","Accept-Encoding: identity")' in session and 'Range: bytes=' not in session
assert not (java/'VideoRangeRelay.java').exists() and not (java/'VideoRangeStore.java').exists() and 'transport(' not in session
assert 'smoothScrollTo(0,0)' not in (java/'HomePanel.java').read_text()
assert 'GesturePolicy.dismissMini' in overlay and 'clearSamples' in (java/'DiskCache.java').read_text()
assert 'beginStartupRefresh' not in session and 'mp4Startup' not in session
assert not (java/'StreamRecovery.java').exists() and not (java/'StartupSources.java').exists() and not (java/'BiliCdnProbe.java').exists()
print('PASS PiP wiring, stable seek layout, direct MPV and native cache without CDN fallback')
assert 'request.action!=VideoOpenRequest.Action.OPEN' in main
assert 'HistoryRepository.resumePosition' in (java/'MediaOpenCoordinator.java').read_text()
assert 'new LoadingVideoFrame' in overlay and 'resumeAt=opening.position()' in overlay
print('PASS automatic resume and loading gesture wiring')
assert 'VideoSurfaceState<Surface>' in session and 'session.surfaceSize(generation,w,height)' in overlay
assert 'videoProperty(m,"vid","auto")' in session and 'videoProperty(mpv,"vid","no")' in session
assert 'VideoOutputHealth' in session and 'session.restoreVideo()' in overlay
assert 'loadfile' not in session.split('private void restoreVideoOutput(',1)[1].split('private void checkVideoOutput(',1)[0]
print('PASS generation-bound surface callbacks and independent video-output recovery')

# True DASH Surface loss may suspend video only; no audio selection, load or pause.
detach=session.split('private void detach(){',1)[1].split('private boolean suspendIndependentVideo(',1)[0]
assert '\"vid\"' not in detach and '\"aid\"' not in detach and 'loadfile' not in detach and '\"pause\"' not in detach
assert 'restoreVideoTrack||"no".equals(m.getPropertyString("vid"))' in session
assert 'if(!mayPlay())pauseHiddenWorker()' in session and 'session.enableBackgroundAudio();' in overlay
assert 'private volatile BackgroundPolicy.Presentation presentation' in session
print('PASS independent background transition, guarded hidden pause and atomic PiP presentation')
assert 'speedHint.setText("2×")' in overlay and 'speedHint.setTextSize(13)' in overlay
assert 'emit(l->l.holdSpeed(true))' in session and 'emit(l->l.holdSpeed(false))' in session
assert '2× · Nhấn giữ' not in session
print('PASS compact speed badge independent of ordinary gesture hints')

assert 'titleRow.addView(titleSwitch' in overlay and 'detailTitle.setText(media.displayTitle())' in overlay
assert 'panel.addView(seek' in overlay and 'tr.topMargin=contentDragTop>=0?' in overlay
assert 'progressGroup.getParent()' not in overlay and 'controls.getParent()' not in overlay
assert 'if(controlsVisible)bottom=Math.max(bottom,panel.getHeight()+dp(5))' in overlay
assert 'startupRecovery.shouldRefreshVideo' not in session and 'MPV · làm mới API' not in session
print('PASS fixed in-video controls, tabs directly below, no repeated access-denied API refresh')

# Preview is activity-owned, not a video-service client; fallback is callback-driven.
assert "PlaybackService.previewAndroid" not in main and "PlaybackService.previewAndroid" not in overlay
assert "new TtsPreview(this)" in main and "startForegroundService" not in main
assert "pauseSampling();" in session and "refreshBudget" not in session
assert "new BiliSource(app,trace,deadline)" not in session and "awaitReady" in (java/"MediaOpenCoordinator.java").read_text()
assert 'requiredOption(m,"referrer",BiliPlaySession.REFERER)' in session and 'requiredOption(m,"cookies","no")' in session
assert "return raw;" in (java/"NativeMedia.java").read_text()
assert "PlaybackService" not in (java/"TtsPreview.java").read_text()
print("PASS independent TTS preview, no CDN fallback and stream headers")

source=(java/'BiliSource.java').read_text();play=(java/'BiliPlaySession.java').read_text();streams=(java/'StreamQuality.java').read_text()
assert 'player/wbi/playurl?bvid=' in source and 'setQueryParameter("platform","pc")' not in play
assert 'BiliPlaySession.API_UA' in source and 'BiliPlaySession.PLAYBACK_UA' in session
assert '/x/frontend/finger/spi' in source and 'BiliCookie.withDevice' in source
assert 'setQueryParameter("fnval","4048")' in play and 'setQueryParameter("web_location","1315873")' in play
assert 'JSONObject result=playExact(fetch,path,pgc,qn,false)' in source and 'Math.min(requested,granted)' in source
assert 'source.refreshMedia(media,pref)' in session and 'if(session.failed())retryWithQuality(quality)' in overlay
assert 'qualityScope=scope+":qn="+StreamQuality.requestQn(preference)' in (java/'MediaSourceResolver.java').read_text()
assert 'Math.min(requested,!signedIn&&!pgc?32:vip?127:80)' in play
assert 'startsWith("avc")' in source and 'prefer(x,old)' in source and 'audioTrack.optLong("bandwidth")' in source
assert 'backupUrl' not in source and 'backup_url' not in source and 'videoUrls' not in streams and 'audioUrls' not in streams
assert 'recoverStartup' not in session and 'qualityRecovery' not in session
assert 'restoringQuality=true;loadQuality(rollbackQuality)' in session
print('PASS primary-only selection, web API guest session, native FFmpeg Range, no CDN retry, manual quality rollback')

assert 'preference:127;' in streams and 'Tự động · tốt nhất theo tài khoản' in overlay
piper=(java/'PiperRuntime.java').read_text();app=(java/'BiliApplication.java').read_text()
assert 'PiperRetention.canTrim(PlaybackService.playbackInUse(),warming.get(),now-lastUse,pressure)' in piper
assert 'PiperRuntime.trimMemory("trim "+level)' in app and 'PiperRuntime.releaseMemory()' not in app
assert 'requested.equals(loaded)' in piper and 'Piper · giải phóng model · ' in piper
print('PASS highest permitted Auto quality and process-owned Piper retention')

assert 'advertised.contains(q)' in play and 'restricted.contains(q)' in play
print('PASS native constrained byte budget, default timing/seek and actual response quality menu')

feed=(java/'PlatformVideoPanel.java').read_text();browse=(java/'BrowsePanel.java').read_text()
assert 'addTab("Tìm kiếm"' not in feed and 'PlayerIconButton.SEARCH' in browse
sheet=(java/'PlayerSheetHost.java').read_text();related=(java/'PlatformVideoPanel.java').read_text()
assert 'new PlayerSheetHost(host,this::closeSheet)' in overlay and 'linesList=new ListView(host)' in overlay and 'media.series().current' in overlay
assert 'new StreamList(host,adapter,header,footer,null)' in related and 'relatedPanel=new PlatformVideoPanel(host,media,about,relatedHeading' in overlay
assert 'sheet.show(' in overlay and 'BottomSheetBehavior' in sheet and 'dispatchTouchEvent' not in sheet
projection=(java/'SessionPlayer.java').read_text()
assert 'new MediaSession(context,"BiliDub")' in projection and 'METADATA_KEY_ART' in projection
assert 'session.setCallback(callback,new Handler(Looper.getMainLooper()))' in projection
assert 'onSeekTo(long position)' in projection and 'ACTION_SEEK_TO' in projection
assert 'session.seekAbsolute(position/1000.0)' in service and 'CoverLoader.load(this,m.cover' in service
assert 'sessionPlayer.token()' in service and 'new SessionPlayer(this,action->' in service
assert 'sessionPlayer.release()' in service and 'sessionPlayer.update(state,seconds,speed)' in service
gradle=(root/'android-tts-bridge/app/build.gradle').read_text()
assert 'androidx.media3:' not in gradle and 'verifyReleaseDependencyGraph' in gradle
assert "it.group == 'androidx.media3'" in gradle
assert 'SimpleBasePlayer' not in projection and 'androidx.media3' not in service
assert 'setActive(false)' in projection and 'STATE_NONE' in projection
picture=(java/'PictureControls.java').read_text()
assert 'builder.setActions(actions)' in picture and 'PendingIntent.getService' in picture and 'FLAG_IMMUTABLE' in picture
assert 'AUDIO_ONLY' in picture and 'putExtra("session",id)' in picture
print('PASS dedicated search, draggable sheets and native system-menu PiP actions')


# The review does not replace the native PiP window or reload media on entry.
assert 'setAutoEnterEnabled' in overlay and 'setSourceRectHint(rect)' in overlay
assert 'if(!inSystemPip())return; // keep original bounds' in overlay
assert 'if(pipChromeHidden())' in overlay and 'hidePipChrome()' in overlay
assert 'VIDEO_RECONFIG=17, SEEK=20, PLAYBACK_RESTART=21' in session
assert 'timing.sample(real,r,now,seekNow,seekEvent,restartEvent)' in session
assert 'put("seek",jumped)' in session
assert 'Boolean.TRUE.equals(buffering),waiting&&timing.requested()' in session
assert 'if(attachedGeneration==generation)detach()' in session
print("PASS native PiP preparation, distinct buffering/seek, MPV restart tracking and generation-exact retire")

# Review 2: no native worker wait on the UI, no PiP-sized hint, no watchdog on transition.
retire=session.split('void surfaceDestroyed(long generation)',1)[1].split('void surfaceSize(',1)[0]
assert '.get(' not in retire and 'worker.execute(' in retire and 'if(attachedGeneration==generation)detach()' in retire
assert 'current.canCheckOutput()' in session and 'current!=observedPresentation' in session
assert 'attachedHeight=target.height;outputTransition()' in session
assert 'pipChromeHidden()||pipBoundsPending' in overlay and 'OnPreDrawListener' in overlay
assert 'pipMode||host.isInPictureInPictureMode()' in overlay
assert 'setFrameBounds(videoRoot,vp)' in overlay
print('PASS nonblocking exact-generation retirement, watchdog transition gate, stable PiP bounds and layout')

assert 'pipMode=host.isInPictureInPictureMode();pipWasVisible=pipMode' in overlay
assert 'status.setContentDescription(session.ready()?null:"Đang mở video")' in overlay
assert 'time.setText(stamp(session.position())+' in overlay
assert overlay.index('if(pipChromeHidden())hidePipChrome();\n        if(newShell)host.mountPlayer(shell);')>0
assert 'lifecycleTrace("destroy config="+isChangingConfigurations()' in main
print('PASS complete PiP configuration flags, retained UI initialization and opt-in Activity lifecycle traces')

# PiP audio-only action is distinct from dismiss, retains the existing service/session.
assert 'session.retainAudioAfterPip();host.finish();' in overlay
assert 'stopOnHidden(pipWasVisible,power==null||power.isInteractive(),audioExit)' in overlay
assert 'session.retainedAudioAfterPip()' in service and 'audioOnlyDetached=false' in session
assert 'm.id.equals(intent.getStringExtra("session"))' in service
assert 'PlayerSessionPort.AUDIO_ONLY.equals(action)' in session and 'observer.audioOnlyRequested()' in session
assert 'refreshPipActions();return;' in overlay and 'if(!target.hasGeometry())' in session
assert (root/'android-tts-bridge/app/src/main/res/drawable/ic_pip_audio.xml').exists()
print('PASS native headphone action, retained audio-only session and geometry-first reattachment')

# Independent DASH audio is not globally sought when the real Surface disappears.
suspend=session.split('private boolean suspendIndependentVideo(',1)[1].split('String videoDecoder()',1)[0]
assert 'selected.audio.isEmpty()' in suspend and '!hasAudio(m)' in suspend and 'changingQuality' in suspend
assert suspend.index('videoProperty(m,"force-window","no")') < suspend.index('videoProperty(m,"vid","no")')
assert 'if(!suspendIndependentVideo(m))' in detach
resume=session.split('if(suspendedVideoTrack!=null){',1)[1].split('}else{',1)[0]
assert 'videoProperty(m,"vid",track)' in resume and 'videoProperty(m,"vo"' not in resume
assert all(x not in suspend+resume for x in ('"aid"','"pause"','loadfile','seekCommand('))
assert 'host.dismissUiDialogs();' in overlay.split('private void hidePipChrome(){',1)[1].split('private boolean pipAvailable()',1)[0]
assert 'onPause(){resumed=false;dismissUiDialogs();' in main and 'if(pip)dismissUiDialogs();' in main
assert 'new android.app.AlertDialog.Builder(host)' not in overlay
managed=(java/'UiDialogs.java').read_text()
assert 'UiStyle.dialogContext(owner)' in managed
dialog_style=(java/'UiStyle.java').read_text()
assert 'owner.getWindowManager()' in dialog_style and 'decor.getWindowToken()==null' in dialog_style
assert 'catch(android.view.WindowManager.BadTokenException' in dialog_style
assert dialog_style.index('dialog.show();') < dialog_style.index('host.trackUiDialog(dialog)')
for name in ('BiliAccountActivity.java','WebSourcePanel.java','WebStreamDialog.java','PiperModelOptions.java','AsrModelOptions.java'):
    assert not re.search(r'\b(?:dialog|browser|d)\.show\(\)',(java/name).read_text()),name
assert 'UiStyle.show(owner,dialog)' in managed and '((MainActivity)a).canShowUiDialog()' in (java/'UiStyle.java').read_text() and 'host.trackUiDialog(dialog)' in (java/'UiStyle.java').read_text()
for name in ('TtsChoices.java','TranslationOptions.java','SpeechTextOptions.java'):
    assert 'new AlertDialog.Builder(a)' not in (java/name).read_text()
print('PASS independent DASH video suspension, managed dialog dismissal and late popup guard')

# Build 105 UI only: retain playback service/Surface contracts and cache scope.
covers=(java/'CoverLoader.java').read_text();cache=(java/'CacheOptions.java').read_text();choices=(java/'TtsChoices.java').read_text()
assert 'CoverPath.thumbnail(u.encodedPath())' in covers and 'fetch(app,thumb,url,epoch,web)' in covers
assert 'bindings.get(img)!=token' in covers and 'bindAttempt(ref,url,key,epoch,token,1,web)' in covers
assert 'if(bitmap==null&&!thumb.equals(url)&&FeedCache.usable(epoch))' in covers
assert 'Spinner audio;' not in cache and 'storage.clearCache()' in cache
assert 'dragFullscreen(mode[0],dy,fullscreenBase[0])' in overlay and 'dragMiniDismiss(dismissAxis,dx,dy,startX,startY)' in overlay
assert 'sheet.setHeadingAction(page==PlayerContentTabs.TRANSCRIPT?()->runUiAction("textRules"):null)' in overlay and 'SpeechTextOptions.show(host,home::refresh)' in overlay
assert 'setHeadingAction(null)' in overlay and 'behavior.setState(BottomSheetBehavior.STATE_COLLAPSED)' in sheet
assert 'boolean follow=!s.canScrollVertically(1)' in choices and 'dialog.setOnDismissListener(d->ui.removeCallbacks(refresh))' in choices
print('PASS review 105 cover fallback/recycle guards, cache UI, interactive gestures, sheet and log follow')

# Build 106: one card renderer for live and cached previews, each scope saves its own layout.
history=(java/'HistoryPanel.java').read_text();videoRows=(java/'VideoRows.java').read_text()
assert 'PlayerIconButton.TEXT_EDIT,"Xử lý văn bản"' in sheet
assert 'VideoRows.EXPLORE' in feed and 'VideoRows.HISTORY' in history and 'VideoRows.RELATED' in related
assert 'adapter=rows(visible,titles' in history and 'PlayerContentTabs' in (java/'ExplorePanel.java').read_text()
assert 'adapter.firstItem(list)' in feed and 'adapter.firstItem(list)' in history
assert 'adapter.updateDetail(list,offset' in history and 'list.getHeaderViewsCount()+layout.row' in videoRows
assert 'layout==VideoLayout.GRID&&click!=null' in videoRows and 'index>=size()' in videoRows
assert 'if(active&&validScope())' in (java/'PlatformVideoRows.java').read_text() and 'CoverLoader.bind(image,url,FeedCache.epoch())' in history
assert 'new AspectCover(host,avatar)' in videoRows and 'VideoLayout.thumbnailHeight(width,iw,ih)' in videoRows
print('PASS review 106 independent layout preferences, shared previews, logical scroll and per-card actions')
# Titles must wrap at the final card width, not inherit the translation button height.
assert 'setOrientation(HORIZONTAL);setBaselineAligned(false)' in videoRows
assert 'FrameLayout titleRow=new FrameLayout(host)' in videoRows
assert 'titleRow.addView(title,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP|Gravity.START))' in videoRows
assert 'titleRow.addView(toggle,new FrameLayout.LayoutParams(dp(40),dp(36),Gravity.TOP|Gravity.END))' in videoRows
assert 'bindToggle(index,card.toggle);card.updateTitleInsets()' in videoRows
assert 'toggle.getVisibility()==VISIBLE?dp(44):0' in videoRows
print('PASS card title wrap-content, independent translation action, recycled title inset')


# Review 8: tabs live outside the scrolling list, only body transitions; history piggybacks on sampling.
tabs=(java/'PlayerContentTabs.java').read_text()
recorder=(java/'HistoryRecorder.java').read_text();sync=(java/'HistorySync.java').read_text();historyApi=(java/'BiliHistoryApi.java').read_text()
assert 'new TabLayout(' in tabs and 'COMPACT_TAB' in tabs and 'new ViewPager2(' in tabs and 'new TabLayoutMediator(' in tabs
assert 'SCROLL_STATE_IDLE' in tabs and 'selected.accept(active)' in tabs
assert 'new View[]{info,comments,transcript}' in tabs and 'new View[]{infoPage}' in overlay
assert 'shell.addView(sheet' in overlay and 'contentTabs.barVisible(false)' in overlay
assert 'seriesActive)CoverLoader.bind' in overlay and 'adapter.active(value)' in related
assert 'historyRecorder.observe(app,position,now,run' in session
assert 'cadence.due(' in recorder and 'HistoryRepository.syncEnabled' in sync and 'HistoryRepository.isLatest' in sync
assert '/x/click-interface/web/heartbeat' in historyApi and '.add("played_time"' in historyApi
assert 'attempt<2' in sync and 'catch(BiliHistoryApi.Rejected' in sync
print('PASS review 107 fixed content tabs, preview-only navigation and opt-in heartbeat wiring')

# Review 108: separate seek + transport, bounded selection popup, manual history restore and series labels.
popup=overlay
seriesTitles=(java/'SeriesTitles.java').read_text()
historyRepo=(java/'HistoryRepository.java').read_text()
assert 'panel.addView(seek,new LinearLayout.LayoutParams(-1,dp(36)))' in overlay
assert 'progressRow.addView(play,' in overlay and 'root.addView(play,' not in overlay
doubleTap=overlay.split('public boolean onDoubleTap(MotionEvent e)')[1].split('public boolean onDoubleTapEvent')[0]
assert 'dispatchUi(binding)' in doubleTap and 'doubleCenter' in doubleTap and 'session.ready()' in doubleTap
assert 'relativeSeek(action.equals("back10")?-10:10)' in overlay and 'togglePlayback();break;' in overlay
assert 'setCustomSelectionActionModeCallback' in popup and 'text.setTextIsSelectable(true)' in popup
assert 'getSelectionStart()' in popup and 'getSelectionEnd()' in popup and 'onDestroyActionMode' in popup
assert 'return seriesTitles==null?e.detail():seriesTitles.detail(e);' in overlay and 'data instanceof SeriesInfo.Episode' in (java/'ThumbnailStatus.java').read_text()
assert 'TitleRepository.Job' in seriesTitles and '!active||!list.isShown()' in seriesTitles
assert 'seriesTitles.active(seriesActive)' in overlay and 'seriesTitles.close()' in overlay
assert 'pull(true)' in history and 'pull(false)' in history and 'scope=? AND at<?' in historyRepo
assert 'stored+"/"+rows.size()' in sync and 'if(LOCAL.equals(scope)' in historyRepo
print('PASS review 108 full-width seek, center double tap, constrained popup, series and history restore wiring')

# Integration 110: retain native lifecycle and review tabs.
assert 'portraitFullscreen||host.getResources()' in overlay
assert 'void enterFullscreen(boolean portrait)' in overlay and 'void exitFullscreen()' in overlay
assert '"Bình luận"' in tabs and 'sheetMode==SheetMode.PAGE&&contentPage==1' in overlay
assert 'SheetMode.CHANNEL' in overlay and 'media.authorId()' in overlay
assert 'commentsPanel.close()' in overlay and 'authorPanel.close()' in overlay and 'social.close()' in overlay
assert 'staleFollowing(updated)' in feed and 'FeedCache.markFollowingChanged' in source
print('PASS portrait fullscreen, lazy community tabs and scoped follow refresh')
audio_output=(java/'AudioOutput.java').read_text()
assert 'v.adaptive&&v.started&&duration<=0' in audio_output
assert 'UiDialogs.alert(host)' in (java/'SocialControls.java').read_text()
print('PASS completed narration guard and managed follow confirmation')

# 111: presentation-only fullscreen and selection tools.
assert 'ViewGroup desired=inline?shell:panel' in overlay and 'thinProgress' in overlay
assert 'fullscreenPanelTouch()' in overlay and 'transcript.setTranslationY(visual)' in overlay
assert 'lockHold();mode[0]=10' in overlay and 'if(!holdLocked||action==MotionEvent.ACTION_CANCEL)endHold()' in overlay
assert 'setCustomSelectionActionModeCallback' in overlay and 'markAt(text,a)' in overlay
assert 'onDestroyActionMode' in popup and 'editMarked' in popup and 'setSelectionActive(true)' in popup
assert 'PlayerIconButton.FOLLOW' not in overlay and 'syncTranscript()' in overlay and 'PlayerUiState.showTranscriptSync(' in overlay and 'Switch followBox' not in overlay
community=(java/'CommunityPanel.java').read_text()
assert 'community-comment-v1' in community and 'translationAllowed.getAsBoolean()' in community
assert 'sheetMode==SheetMode.PAGE&&contentPage==1' in overlay and 'source.comments(new JSONArray().put(row.message))' in community
assert 'commentsPanel=new CommunityPanel(host,media)' in overlay and 'source.comments(id,next,offset,latest)' in community and 'x.comments(id,cursor)' in (java/'PlatformCatalog.java').read_text()
assert 'TitleRepository.needsTranslation(r.message,isX)' in community and 'xComments' not in overlay
print('PASS fullscreen panel, hold lock, anchored rule toolbar, visible comment translation wiring')

# 112: compact inline transport, transcript short taps and explicit unknown-follow action.
assert 'layoutInlineRail(vp.height)' in overlay and 'bounds.topMargin=videoHeight-(dp(32)+dp(8))/2' in overlay
assert 'layoutTransport(!mini&&!immersive());updateCaptionPosition()' in overlay
assert 'text.setTextIsSelectable(true)' in overlay and 'text.setOnClickListener(v->{if(item!=null)seekAbsolute(item.start);})' in overlay
follow_control=(java/'SocialControls.java').read_text()
assert 'a==null||a.relation==-1' in follow_control and 'setNeutralButton("Kiểm tra lại"' in follow_control
assert 'relation=on?2:0' in (java/'SocialProvider.java').read_text() and 'e.getClass().getSimpleName()' in follow_control
print('PASS bottom aligned inline rail, short tap seek, confirmed follow and bounded diagnostics')

# 156: transcript is retained but moved to a separate sheet.
assert 'new View[]{info,comments,transcript,series}' in tabs and 'TRANSCRIPT=2,SERIES=3' in tabs
assert 'sheetMode=SheetMode.PAGE' in overlay and 'page==PlayerContentTabs.TRANSCRIPT?transcriptBody' in overlay
assert 'openDynamicPage(PlayerContentTabs.TRANSCRIPT)' in overlay
assert 'contentPage==PlayerContentTabs.TRANSCRIPT' in overlay and 'seriesActive=page==PlayerContentTabs.SERIES' in overlay
assert 'if(!transcriptActive()||linesAdapter==null' in overlay and 'if(!transcriptActive()||!query.equals(transcriptQuery())' in overlay
assert 'PlayerIconButton.TEXT_EDIT,"Xử lý văn bản"' in sheet and 'setHeadingAction(page==PlayerContentTabs.TRANSCRIPT?' in overlay and 'hideTranscriptInput()' in overlay
print('PASS retained transcript sheet, active-only work, preserved controls and one fullscreen handle')

# 113: rail is a sibling at the video/tab boundary, not a translated/clipped child.
assert 'shell.addView(seek,new FrameLayout.LayoutParams(-1,dp(32),Gravity.TOP))' in overlay
assert 'setFrameBounds(seek,bounds);bringFrontIfNeeded(seek)' in overlay
assert 'seek.setPadding(horizontal,inline?dp(8):0,horizontal,0)' in overlay
assert 'getParent()!=shell||controlsVisible' in overlay and 'syncInlineRail()' in overlay
touch=overlay.split('private void installPreciseSeek(')[1].split('private void rotateScreen()')[0]
assert touch.count('seekAbsolute(')==1 and 'seekDrag.finish' in touch and 'ACTION_UP' in touch
assert 'ACTION_POINTER_DOWN' in touch and 'cancelSeekGesture()' in touch and 'requestDisallowInterceptTouchEvent(true)' in touch
assert 'suppressInlineRail(true)' in overlay and 'suppressInlineRail(false)' in overlay
print('PASS edge seek overlay, preview-only drag and cancelled gestures')

# 114: relative scrubbing never jumps on DOWN, and the existing tab follows the video.
assert 'bar.getProgress(),width,bar.getMax(),ViewConfiguration.get(host).getScaledTouchSlop()' in touch
assert 'else restoreSeekPreview()' in touch
assert 'transcript.setTranslationY(GesturePolicy.tabOffset(top,height,transcript.getTop()))' in overlay
assert 'settleMinimize(up&&dy>dp(55),finger.y)' in overlay and 'minimizeSettle.start(dragFraction,commit?1:0,velocity' in overlay
assert 'drawPlayerDrag(t)' in overlay
assert 'if(resetTab)transcript.setTranslationY(0)' in overlay
motion=(java/'NativeMotion.java').read_text()
assert 'SpringAnimation(new FloatValueHolder(from))' in motion and 'setStartVelocity(velocity)' in motion
assert 'motion=null;' in motion and 'if(old!=null)old.cancel()' in motion and 'if(motion!=next)return' in motion
assert 'if(!canceled){update.apply(target);complete.run();}' in motion
assert 'tracker.computeCurrentVelocity(1000,' in motion and 'raw.offsetLocation(e.getRawX()-e.getX(),e.getRawY()-e.getY())' in motion
assert 'pauseMiniMotionForTouch()' in overlay and 'minimizeSettle.cancel();miniTransition.cancel();floatingDockX.cancel();floatingDockY.cancel();fullscreenSpring.cancel()' in overlay
assert 'floatingDockX.running()||floatingDockY.running()' in overlay
assert 'FloatingMiniPolicy.flingFraction(top+dy,' in overlay
assert 'floatingDockX.start(tx,0,vx,.5f' in overlay and 'floatingDockY.start(ty,0,vy,.5f' in overlay
assert 'FloatingMiniPolicy.dismissDown(dx,dy,videoRoot.getY()' in overlay and 'FloatingMiniPolicy.hide(nextX,' in overlay
assert 'if(--pending[0]==0&&token==miniMotionGeneration)' in overlay
assert 'GesturePolicy.elastic(' in overlay and 'GesturePolicy.springVelocity(' in overlay
assert 'sideSettle.start(sideVisualOffset,open?0:width,vx' in overlay and 'GesturePolicy.sidePaneCommit(wasOpen,sideDragOffset,width)' in overlay
assert 'android.animation.ValueAnimator' not in overlay
print('PASS spring release velocity, cancellation and elastic gesture wiring')
print('PASS relative seek and synchronized tab minimize presentation')

# One MPV timeline; background video suspension and TTS volume remain independent.
assert 'mpv.command("loadfile",source.video,"replace")' in session
assert 'if(!selected.audio.isEmpty())' in session and 'audio-add' in session
for removed in ('MediaMode','NarrationClock','MEDIA_MODE','modeMenu','sampleNarration','requestMode'):
    assert removed not in session and removed not in overlay,removed
assert not (java/'MediaMode.java').exists() and not (java/'NarrationClock.java').exists()
assert 'void playbackMenu()' in overlay and 'listenInBackground()' in overlay

# General preferences have one owner; quick player actions keep the current session.
general=(java/'HomePanel.java').read_text()
quick=overlay.split('private void playbackMenu(){',1)[1].split('private void recoveryMenu(){',1)[0]
assert 'Chế độ phát ·' not in quick and 'Nghe nền' not in quick
for label in ('Tốc độ','Chất lượng','Video và TTS','Cài đặt chung'):
    assert label in quick,label
for label in ('Giải mã video','Gộp câu TTS','Kiểu trình thu nhỏ','Kích thước và vị trí','Giảm tốc video khi TTS chậm','Giảm âm video khi TTS đọc'):
    assert label in general and label not in quick,label
prefs_contract=(java/'PreferenceStore.java').read_text()
for name,key in (('DECODER','videoHwdec'),('MERGE_MODE','cueMergeMode'),('MERGE_GAP','cueMergeGap'),('MERGE_SPAN','cueMergeSpan'),('CAPTION_SIZE','captionSize'),('CAPTION_OFFSET','captionOffset'),('FLOATING_MINI','floatingMini'),('ADAPTIVE_SLOW','adaptiveSlow'),('DUCK_VIDEO','duckVideo'),('CAPTIONS','nativeCaptions')):
    assert 'PreferenceStore.'+name in general and name+'=key("'+key+'",' in prefs_contract,key
assert 'setMini(true);browse.select(BrowsePanel.SETTINGS);home.refresh();' in overlay
assert 'this::toggleCaptions' in overlay and 'put(PreferenceStore.CAPTIONS,!showCaptions)' in overlay
assert 'preferences.subscribe(playerPrefsListener)' in overlay and 'preferences.unsubscribe(playerPrefsListener)' in overlay
assert 'if(PreferenceStore.DECODER.matches(key))submit(this::applyVideoDecoder)' in session
assert '))applyDefaultMerge();' in session and 'playback.setMergePolicy(defaultMerge())' in session
print("PASS persistent shared settings, quick controls, CC toggle, live updates and session-safe navigation")

# Subtitle discovery starts independently before playurl, with one transferred job.
bili=(java/'BiliSource.java').read_text()
opening=(java/'MediaOpenCoordinator.java').read_text()
resolution=(java/'MediaSourceResolver.java').read_text()
prefetch=(java/'SubtitlePrefetch.java').read_text()
svc=(java/'SubtitlePipeline.java').read_text()
assert bili.index('early.accept(subtitleIdentity("/bangumi/') < bili.index('JSONObject media=playComplete(fetch,"player/web/playurl')
# Check the UGC method in isolation, including both early and confirmed-retry handoffs.
ugc=bili.split('public static JSONObject resolveVideoMedia(Video v,Fetcher fetch,Consumer<String> progress,int qn,Consumer<JSONObject> early)',1)[1].split('private static String exactVideoPath',1)[0]
assert ugc.index('String route="/video/"') < ugc.index('if(!exclusive)early.accept(subtitleIdentity(route,meta))') < ugc.index('JSONObject media=playComplete(fetch,path')
assert ugc.index('JSONObject media=playRecovery(fetch,') < ugc.index('early.accept(subtitleIdentity(route,confirmed))') < ugc.index('return mediaPayload(route,confirmed,media)')
assert 'next.equals(identityKey)' in prefetch and prefetch.index('task.cancel(true)') < prefetch.index('identityKey=next') < prefetch.index('source=request')
assert 'session().wbiKey()' in bili and 'prefetch::start' in resolution
assert 'prefetch.start(data,"")' in resolution and 'trace,source.prefetch())' in opening
assert 'if(!adopted)source.closePrefetch()' in opening and 'if(sub!=null)sub.close()' in resolution
assert 'new Thread(task,"bili-subtitles-prefetch").start()' in prefetch and 'task.cancel(true)' in prefetch
assert 'resolved=job.await()' in svc and 'nativeMedia.get()!=expected||subtitleJob!=job' in svc
lookup_failure=svc.split('try{resolved=job.await();}',1)[1].split('throw lookup;',1)[0]
assert 'running.getAsBoolean()&&nativeMedia.get()==expected&&subtitleJob==job&&job.sameAccount()' in lookup_failure
assert 'expected.selectedSubtitleChoice.isEmpty()&&!expected.hasSubtitles' in lookup_failure
assert 'CancellationException' in lookup_failure and 'fallbackAuto(expected,lookup)' in lookup_failure
assert 'originalSubtitleState=2' not in lookup_failure
assert 'job.sameAccount()' in svc and 'expected.cid.equals(track.cid)' in svc
print("PASS parallel CID-first subtitle handoff, single owner, cache path and cancellation guards")

# X thumbnails and portrait minimize retain the existing cover/session and drag pipelines.
xp=(java/'ExplorePanel.java').read_text()
x_rows=(java/'PlatformVideoRows.java').read_text()
x_panel=(java/'PlatformVideoPanel.java').read_text()
assert 'new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOR_YOU,select)' in xp and 'new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOLLOWING,select)' in xp and 'new PlatformVideoPanel(host,media,about,relatedHeading,' in overlay
assert 'new PlatformVideoRows(host,visibleRows,related?VideoRows.RELATED:' in x_panel
assert 'new XSource(' not in xp and '.browse(' not in xp
catalog=(java/'PlatformCatalog.java').read_text()
assert 'new XSource(' not in x_panel and 'source.videos(' in x_panel and catalog.count('new XSource(')==1 and 'x.browse(XTimeline.Mode.valueOf(q.mode.name()),q.subject,q.cursor)' in catalog
assert 'job==source&&scope.equals(session)&&session.equals(accountScope())' in x_panel
assert 'previous=job;job=null;closeSource(previous)' in x_panel
assert 'boolean prepareScope(){' in x_panel and 'rows.clear();visibleRows.clear();selectedAuthor="";authorEntries.clear();channelStates.clear();seen.clear();updateAuthors();cursor="";loaded=false' in x_panel
assert 'seen.add(row.key())' in x_panel and 'next.equals(after)' in x_panel
assert 'if(active&&scope.equals(accountScope())' in x_panel
assert 'extends VideoRows' in x_rows and 'class VideoRow extends' not in xp
assert 'CoverLoader.bind(target,url,FeedCache.epoch())' in x_rows and 'TitleRepository.Job' in x_rows
assert 'if(!web&&XMetadata.cover(key).isEmpty())bld.header("Referer"' in covers
assert 'return media.portraitVideo()&&portraitFullscreen' in overlay
assert 'GesturePolicy.playerSwipe(dx,dy,slop,immersive(),portraitFull)' in overlay
assert '(immersive()&&!portraitVideoFullscreen())' in overlay
print('PASS X cover recycling and portrait fullscreen exits before minimizing')
assert 'xRelated' not in overlay and 'relatedPanel.contentList()' in overlay
assert 'commentsPanel.contentList()' in overlay and 'GesturePolicy.draggedHeight(' in overlay
assert 'player.portraitTouch(e)' in main and 'super.dispatchTouchEvent(cancel)' in main
assert 'SCROLL_STATE_TOUCH_SCROLL&&follow' in overlay and 'smoothScrollToPositionFromTop' in overlay
assert 'Intent.ACTION_PROCESS_TEXT' in (java/'TextActions.java').read_text() and 'TextActions.lookup' in popup
assert 'int vh=inlineVideoHeight(w,h)' in overlay
assert 'relatedPanel.active(visible&&contentPage==0||browseResumed' in overlay and 'sheetMode==SheetMode.PAGE&&contentPage==1' in overlay
assert 'miniTransition.start(from,target,velocity,.5f,height->' in overlay and 'layoutPortraitViewport(portraitSpringHeight)' in overlay
assert 'transcript.setTranslationY(GesturePolicy.lerp(tabOffset,0,t))' in overlay
assert 'new PlayerContentTabs(a,new View[]{videos[0].view,videos[1].view}' in xp
assert 'BottomNavigationView' in browse and 'new SwipePager(' not in browse and 'setOnItemSelectedListener' in browse
assert 'UiStyle.pullRefresh(host,list' in x_panel
assert 'videos[page].active(false);page=index' in xp and 'if(resumed&&!searching)videos[page].active(true)' in xp
x_source=(java/'XSource.java').read_text()
assert 'NetworkCleanup.close(client,running)' in x_source and 'client.connectionPool().evictAll()' not in x_source
assert 'NetworkCleanup.scopedClient(TRANSPORT)' in x_source and 'NetworkCleanup.closeRetainingPool(client,running)' in x_source
for name in ('AsrHttpDataSource.java','BiliHistoryApi.java'):
    scoped=(java/name).read_text()
    assert 'NetworkCleanup.scopedClient(TRANSPORT)' in scoped and 'NetworkCleanup.closeRetainingPool(client,' in scoped
    assert 'client.connectionPool().evictAll()' not in scoped
cleanup=(java/'NetworkCleanup.java').read_text()
assert 'transport.newBuilder().dispatcher(new Dispatcher()).build()' in cleanup
assert 'connectionPool().evictAll()' not in cleanup.split('public static void closeRetainingPool',1)[1].split('public static void close(',1)[0]
app=(java/'BiliApplication.java').read_text()
covers_memory=(java/'FeedCovers.java').read_text().split('public static synchronized void trimMemory',1)[1].split('public static Bitmap decode',1)[0]
assert 'FeedCovers.trimMemory(true)' in app and 'FeedCovers.trimMemory(false)' in app and 'ModelMemory.trimOnPressure()' in app
assert 'LegacyVideoCache.clear(' not in app and '.remove("videoCacheMB")' not in app and '.remove("mpvBufferMB")' not in app
assert 'MEMORY.evictAll()' in covers_memory and 'MEMORY.trimToSize(MEMORY_LIMIT/2)' in covers_memory
assert '.recycle(' not in covers_memory and 'FeedCache.' not in covers_memory
assert 'if(!heading.contentEquals(title.getText()))title.setText(heading)' in (java/'PlayerSheetHost.java').read_text()
assert 'UiStyle.describe(play,f.stopped?' in overlay and 'UiStyle.describe(miniPlay,f.stopped?' in overlay
assert 'if(caption.getVisibility()!=captionVisibility)' in overlay
assert 'if(transcriptAsr.getVisibility()!=visibility)' in overlay
assert 'rendererConfig!=playerUi' in overlay and 'return uiRenderer' in overlay
assert 'framePositionSecond!=seconds||frameDurationSecond!=totalSeconds' in overlay
assert 'Double.compare(rate,displayedRate)!=0' in overlay
icons=(java/'PlayerIconButton.java').read_text()
assert 'private static final String[] KEYS=' in icons and 'glyphTint!=stateColor' in icons
assert 'hasGlyphTint=false;glyph=' in icons
covers_io=(java/'CoverLoader.java').read_text()
assert 'pool.allowCoreThreadTimeOut(true)' in covers_io and 'new ArrayBlockingQueue<>(64)' in covers_io
assert 'BridgeLog.shortError(' in overlay and 'BridgeLog.shortError(' in session

assert 'if(closed)return;' in x_source.split('public synchronized void close(){',1)[1]
print('PASS X async cleanup, persistent swipe tabs, refresh and portrait animation')

# X platform settings share one account action and affect only subsequent X media opens.
x_options=(java/'XAccountOptions.java').read_text()
assert 'XAccountOptions.settings(a,this::refresh)' in general and 'this::account' not in xp
assert 'XSessionStore.clear(host)' in x_options and 'XLoginActivity.class' in x_options
assert 'prefs.get(PreferenceStore.X_LOW_QUALITY)' in resolution and 'xs.resolve(raw,xLowQuality)' in resolution
assert 'XMetadata.selectMp4(info.optJSONArray("variants"),low)' in (java/'XGraphql.java').read_text()
assert 'Playback.cleanAsrText(engine.recognize(pcm))' in (java/'AsrJob.java').read_text()
assert 'String text=cleanAsrText(raw);int n=lines.length;' in (java/'Playback.java').read_text()
print('PASS X shared settings routing and ASR non-speech cue gate')

# Compact settings index reuses existing pages and preferences; back is local to Settings.
for name in ('Tài khoản và nền tảng','Trình phát','Dịch thuật','Giọng đọc','Nhận dạng âm thanh (ASR)','Phụ đề','Dữ liệu và bộ nhớ','Chẩn đoán'):
    assert name in general,name
assert len(re.findall(r'\bgroup\("',general))==8
assert 'category("Nhận dạng âm thanh (ASR)"' in general
assert 'row("Buffer thích ứng"' not in general and 'row("Model Piper"' not in general
assert 'PiperModels.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))||VietTinyModels.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))||io.nmd29.wvttsbridge.runtime.DongLaoRuntime.ENGINE.equals(prefs.get(PreferenceStore.TTS_ENGINE))?View.GONE:View.VISIBLE' in general
assert 'if(page==SETTINGS&&settings.back())return true;' in (java/'BrowsePanel.java').read_text()
assert 'menu.setVisibility(View.GONE)' in general and 'menu.setVisibility(View.VISIBLE)' in general
assert 'asrSummary.setText(AsrConfig.read(a).summary(a))' in general
asr_options=(java/'AsrModelOptions.java').read_text()
assert 'compatible=AsrConfig.compatible(p,config.language)' in asr_options
assert 'if(compatible)labels.add("Chọn model")' in asr_options
assert 'AsrConfig.compatible(p,config.language)' in asr_options
print("PASS compact settings navigation and ASR model compatibility gate")

# Shared account video library, device history separated by platform, read-only upstream calls.
library=(java/'LibraryPanel.java').read_text()
assert 'new String[]{"Đã xem","Đã thích","Đã lưu"}' in library
assert 'new PlatformVideoPanel(host,CatalogMode.Platform.X,CatalogMode.LIKES,play)' in library and 'new PlatformVideoPanel(host,CatalogMode.Platform.BILIBILI,CatalogMode.LIKES,play)' in library
assert 'new PlatformVideoPanel(host,CatalogMode.Platform.X,CatalogMode.BOOKMARKS,play)' in library and 'new PlatformVideoPanel(host,CatalogMode.Platform.BILIBILI,CatalogMode.SAVED,play)' in library
assert 'if(target==HISTORY&&library()!=null)library().prepareScope()' in browse
assert 'if(!searching)return false;hideKeyboard()' in xp and 'new String[]{"Dành cho bạn","Đang theo dõi"}' in xp
assert 'HistoryViewModel.platform(HistoryRepository.entries(' in (java/'StoreHistoryAccess.java').read_text() and 'if(pulling||closed||!history.canSync())' in history
assert 'HistoryRepository.mediaScope(this,nativeMedia.isX)' in service
assert 'static String xScope(Context c){return LOCAL;}' in historyRepo and 'clearPlatform(Context c,String scope,boolean x,Supplier<? extends HistoryMedia> active)' in historyRepo
assert 'if(media.isX()||!HistoryRepository.syncEnabled' in sync
assert 'mode==XTimeline.Mode.LIKES?session.userId' in x_source
print('PASS account library, platform history separation, one X search screen and read-only session scope')


# Persistent platform cache and exact storage accounting.
assert 'putBoolean("browseX",xPlatform)' in browse and 'getBoolean("browseX",false)' in browse
assert 'FeedCache.readPlatform(' in x_panel and 'FeedCache.savePlatform(' in x_panel
assert 'if(firstPage){rows.clear();seen.clear();}' in x_panel and 'if(reset){stopRestore();cancel();}' in x_panel
assert 'FeedCache.usable(cacheEpoch)' in x_panel and 'scope.equals(accountScope())' in x_panel
assert 'getSharedPreferences("platform_nav",0)' in xp and 'getSharedPreferences("platform_nav",0)' in library
assert 'AsrSegmentCache.read(' in (java/'AsrJob.java').read_text() and 'AsrSegmentCache.save(' in (java/'AsrJob.java').read_text()
storage=(java/'StorageAccess.java').read_text()
assert 'storage.snapshot()' in cache and 'StorageInventory.snapshot(app)' in storage and 'compactTranslation()' in (java/'BiliApplication.java').read_text() and 'storage.clearCache()' in cache
assert 'StorageInventory.clean(this)' in (java/'BiliApplication.java').read_text()
print("PASS persistent platform navigation, snapshot guards, ASR cache and storage inventory wiring")
# v0.12.60: disposable audio is physically in Android cache, with legacy migration and separate accounting.
disk=(java/"DiskCache.java").read_text()
assert 'new File(c.getCacheDir(),AudioCacheMigration.DIRECTORY)' in disk
assert 'new File(c.getFilesDir(),AudioCacheMigration.DIRECTORY)' in disk
assert 'storage.migrateAudio()' not in cache and 'Snapshot snapshot(){return StorageInventory.snapshot(app);}' in storage and 'migrateAudio()' in (java/'BiliApplication.java').read_text()
# v0.12.61: separate web-source configuration, bounded cache and no playback engine changes.
web=(java/'WebSourcePanel.java').read_text();web_source=(java/'WebSource.java').read_text();web_cache=(java/'WebSnapshot.java').read_text()
assert 'new WebSourcePanel(a,open)' in browse and 'putBoolean("browseWeb",webPlatform)' in browse
assert 'new PlatformVideoRows(' in web and 'catalog.read(' in web and 'catalog.save(' in web and 'FeedCache.readWeb(' in (java/'WebCatalogAccess.java').read_text() and 'FeedCache.saveWeb(' in (java/'WebCatalogAccess.java').read_text()
assert 'generation==token' in web and 'FeedCache.usable(e)' in web and 'request.browse(config)' in web
assert 'followRedirects(false)' in web_source and 'publicAddress(ip)' in web_source
assert 'WebVideoMetadata.mediaLink(r.page)' in web_cache and '.put(r.media)' not in web_cache
assert 'if(!web&&XMetadata.cover(key).isEmpty())' in covers and 'CoverLoader.bindWeb' in (java/'PlatformVideoRows.java').read_text()
assert 'WebSource' not in (java/'MediaOpenCoordinator.java').read_text()
print('PASS isolated web source list/cache, cancellation, public URL policy and unchanged media resolution')
web_resolver=(java/'WebStreamResolver.java').read_text()
web_dialog=(java/'WebStreamDialog.java').read_text()
web_asr=(java/'AsrAudio.java').read_text()
assert 'request.header("Referer",safe)' in web_resolver and 'probe(u,referrer,true,true)' in web_resolver
assert 'WebPlaybackContext.observed(req.getRequestHeaders())' in web_dialog
assert 'if(!manifest)request.header("Range","bytes=0-262143")' in web_resolver
assert 'if(response.code()==401||response.code()==403)throw new IOException(denial(' in web_resolver
assert 'completeManifest(response.code(),response.header("Content-Range"))' in web_resolver
assert 'source.fetchFrame(frame.url,b.url)' in web_resolver and '!scope.equals(WebPlaybackContext.origin(url))' in web_source
assert 'observed.reset()' in web_dialog and 'observed.add(navigation,candidate)' in web_dialog and 'observed.get(navigation,candidates.get(i).url)' in web_dialog
assert 'requiredOption(m,"referrer",media.webReferrer)' in session and 'requiredOption(m,"cookies","no")' in session
assert 'headers.put("Referer",media.webReferrer)' in web_asr
print('PASS public web referrer propagation through probe, MPV and direct audio ASR; cookies remain disabled')


# X profile and explicit social actions: separate account scope and playback.
x_actions=(java/'XActions.java').read_text()
x_controls=(java/'SocialControls.java').read_text()
social_provider=(java/'SocialProvider.java').read_text()
x_account=(java/'AuthorPanel.java').read_text()
x_social=(java/'XSocialRefresh.java').read_text()
assert 'new AuthorPanel(host,media.isX()?SocialProvider.x(host):SocialProvider.bili(host)' in overlay and 'new SocialControls(host,provider,media.postId(),authorId,null)' in overlay
assert 'CatalogMode.FOLLOWED_USERS' in x_account and 'CatalogMode.FOLLOWERS' in x_account
assert 'changeTweetState(action,id,on)' in social_provider and 'changeFollowProfile(id,before.id,on)' in social_provider
assert 'original.value(kind)' in x_source and 'result.value(kind)' in x_source and 'XActions.accepted' in x_source
assert 'session==null' in x_source and 'expected.equals(provider.scope())' in x_controls
assert 'FeedCache.removePlatform' in x_social and 'clearAll' not in x_social and 'clearLists' not in x_social
print('PASS native X profile/interaction UI, account-scope refresh and confirmed action wiring')

# VAD changes only ASR input and preserves existing cache identities when unavailable/off.
vad_job=(java/'AsrJob.java').read_text();vad_runtime=(java/'AsrVad.java').read_text();vad_cache=(java/'AsrSegmentCache.java').read_text()
assert 'vad.select(samples)' in vad_job and 'quiet?java.util.Collections.emptyList()' in vad_job and 'filter.reject(pcm)' not in vad_job
assert vad_job.index('vad.select(samples)') < vad_job.index('engine.recognize(pcm)')
assert 'AsrSegmentCache.scope(app,media,config,false)' in vad_job and 'return vad?CueContext.hash(base,AsrVad.PROFILE):base;' in vad_cache
assert 'SherpaLoader.prepare(c)' in vad_runtime and 'config.setNumThreads(1)' in vad_runtime
assert 'vad.reset()' in vad_runtime and 'vad.flush()' in vad_runtime and 'SHA.equals(PiperModels.sha(model))' in vad_runtime
assert '"OnlineStream", "Vad", "OfflineTts"' in (root/'tools/prepare-sherpa.py').read_text()
print('PASS VAD before ASR inference, fallback, separate ASR cache and pinned Sherpa loader')

memory=(java/'ModelMemory.java').read_text();resident=(java/'ResidentModel.java').read_text()
assert 'ModelMemory.startup(getApplicationContext())' in (java/'MainActivity.java').read_text()
assert not (root/'android-tts-bridge/app/src/main/java/dev/ihorshevchuk/piper/engine/PiperEngine.java').exists()
assert 'files.publish(probe.getSamples()' in piper and 'PiperRuntime.migrateInstalled(c)' in memory
assert 'SherpaLoader.prepare(context)' in piper and 'new OfflineTts(null,cfg)' in piper and 'PiperEngine' not in piper
assert 'AsrJob.preload' not in memory and 'void preload(' not in vad_job
assert 'PiperRuntime.warmSelected' not in memory and 'TranslationModels.warmSelected' not in memory
assert 'PiperRuntime.trimIdle()' in memory and 'scheduleIdleTrim()' in service
assert 'finally{LOCAL.clear();VAD.clear();' in vad_job and 'cursor>=media.duration-.02&&engine!=null&&"offline".equals(config.mode)' in vad_job
assert 'engine="offline".equals(config.mode)?local(app,config):AsrRecognizer.open(app,config)' in vad_job
assert 'BridgeLog.captureMemory()' in (java/'TtsChoices.java').read_text() and 'BridgeLog.captureMemory()' in (java/'PlaybackDiagnostics.java').read_text()
assert 'android.os.Debug.getMemoryInfo(m)' in (java/'BridgeLog.java').read_text()
assert 'RuntimeAccess.beginMutation(PlaybackService.playbackInUse())' in memory
assert 'ResidentModel<AsrRecognizer>' in vad_job and 'ResidentModel<AsrVad>' in vad_job
assert 'if(engine!=null&&!"offline".equals(config.mode))engine.close()' in vad_job
assert 'catch(InterruptedException e){throw e;}' in vad_job
assert 'Giải phóng tất cả' not in memory and 'TranslationModels.releaseIfUnselected(app)' in memory
assert 'TranslationRuntime.trimMemory(pressure)' in memory and 'PiperRetention.IDLE_GRACE_MS+1000' in memory
print('PASS lazy native models, serial ASR release, automatic idle trim, pressure gate and shared memory diagnostics')

checks=(java/'SubtitleFeedChecks.java').read_text();status=(java/'SubtitleStatus.java').read_text();feed=(java/'PlatformVideoPanel.java').read_text()
assert 'newFixedThreadPool(2' in checks and 'active.size()>=2' in checks
assert 'checkVisibleSubtitles()' in feed and 'subtitleChecks.suspend()' in feed
assert 'prefetched.size()<2' in checks and 'feedIdentity(item,true)' in bili
assert 'SubtitleStatus.read(accountContext,scope,info.bvid,info.aid,info.cid,info.part)' in bili
assert 'URL_TTL=2*60*1000L' in status and 'put("time",r.time)' in status and 'put("url"' not in status
print('PASS visible-card subtitle probing, bounded raw prefetch, account/part hints and no persisted URLs')

# 0.13: only the committed Bilibili following page may open its feed.
assert 'FOLLOWING=1,HISTORY=2,SETTINGS=3' in browse and 'browsePageV2' in browse
assert 'new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.FOLLOWING,play)' in browse and 'new PlatformVideoPanel(a,CatalogMode.Platform.X,CatalogMode.FOLLOWING,play)' in browse
assert 'new PlatformVideoPanel(a,CatalogMode.Platform.BILIBILI,CatalogMode.FOLLOWING,play)' in browse.split('private void attach()')[1] and 'dragPage(' not in browse
assert 'surface.getHolder().setFixedSize' in overlay and 'surface.getHolder().setSizeFromLayout()' in overlay
assert 'pinch.onTouchEvent(e)' in overlay and 'videoRoot.getHeight(),shell.getHeight(),dp(6)' in overlay
print('PASS navigation migration, following isolation and inline buffer wiring')

shelf=(java/'RecentShelf.java').read_text()
assert 'access.read(null,' in shelf and 'HistoryRecorder.afterPending(' in (java/'StoreHistoryAccess.java').read_text() and 'token!=revision' in shelf
assert 'HistoryViewModel.platform(' in (java/'StoreHistoryAccess.java').read_text() and 'shownScope.equals(history.scope(false))' in shelf
assert 'new PlayerContentTabs' in xp and 'UiStyle.pullRefresh' in feed and 'pull.setRefreshing(false)' in feed
assert 'minifyEnabled true' in gradle and 'shrinkResources true' in gradle
print('PASS scoped recent history, Material tabs, AndroidX refresh and release shrinking')

stream=(java/'StreamList.java').read_text()
assert 'extends RecyclerView' in stream and 'getBindingAdapterPosition()' in stream
assert 'scrollToPositionWithOffset' in stream and 'isComputingLayout()' in stream
for name in ('PlatformVideoPanel','HistoryPanel','CommunityPanel'):
    assert 'new StreamList(' in (java/(name+'.java')).read_text()
assert 'showSettings()' in general and 'personal.setLibrary(shelf)' in general and 'view.addView(shelf)' in (java/'PersonalPanel.java').read_text()
assert 'new Slider(' in general and 'UiStyle.switchControl(a)' in general
assert 'setTitle("Nền tảng").setSingleChoiceItems' in browse and 'UiStyle.transition(content)' in browse
assert 'transcriptHeader.addView(toggle,k' in overlay and 'transcriptLayers[k]=!transcriptLayers[k]' in overlay
assert 'NativeMotion.enabled()' in (java/'UiStyle.java').read_text()
print('PASS recycled streams, separate profile/settings, motion guard and independent transcript chips')

# P4: extraction keeps one owner for each pipeline, use existing locks and immutable translation context.
service=(java/'PlaybackService.java').read_text()
subtitle=(java/'SubtitlePipeline.java').read_text()
translation=(java/'CueTranslation.java').read_text()
narration=(java/'NarrationRenderer.java').read_text()
synthesis=(java/'SpeechSynthesis.java').read_text()
assert 'new SubtitlePipeline(this,nativeLock,()->running,()->nativeMedia,playback,translation)' in service
assert 'private AsrJob asrJob' not in service and 'private SubtitlePrefetch subtitleJob' not in service
assert 'nativeMedia.get()!=expected||subtitleJob!=job' in subtitle and 'expected.cid.equals(track.cid)' in subtitle
assert 'running.getAsBoolean()&&nativeMedia.get()==media&&asrJob==null' in subtitle
assert 'nativeMedia.get()!=media||subtitleJob!=null||media.subtitlePending' in subtitle
assert 'new NarrationRenderer(translation,speech,()->speechRules)' in service
assert 'translated.accept(text);' in narration and narration.index('translated.accept(text);')<narration.index('rules.apply(text)')<narration.index('synthesize(language,text,ctx,config)')
assert 'ctx.keys' in translation and 'disk.cues(scope,ctx.keys,output)' in translation and 'disk.translations(legacy,ctx.index,output)' in translation
assert 'gen!=engineGeneration' in synthesis and 'p.id.equals(id)' in synthesis and 't!=engine' in synthesis
assert 'sherpa-piper-v1' in synthesis and 'AndroidTtsFiles.cacheKey' in synthesis
assert 'speech.beginClose()' in service and 'speech.close()' in service
assert 'new TextToSpeech(' not in service and 'new Softsub(' not in service and 'new AsrJob(' not in service
print('PASS P4 subtitle, translation and synthesis ownership, identity, cache and shutdown wiring')

# P6: main-thread navigation does not own source resolution or foreground service startup.
assert 'VideoOpenPolicy.decide(request.raw' in main and 'mediaOpen.webPage(request.raw)' in main
assert 'mediaOpen.create(new MediaOpenAccess.Listener()' in overlay and 'opening.transfer();opening.close()' in overlay
assert 'app.startForegroundService(new Intent(app,PlaybackService.class))' in opening
assert 'main.execute(()->{if(!canceled)listener.available(session);})' in opening
assert 'if(!transferred){if(source!=null)source.closePrefetch()' in opening
assert 'if(!xScope.equals(XSessionStore.scope(app)))' in resolution and 'scope.equals(BiliAccountStore.feedScope(app))' in resolution
assert opening.index('HistoryRecorder.afterPending') < opening.index('PlaybackService.acceptShared') < opening.index('HistoryRepository.resumePosition')
print('PASS P6 opening policy, account/cache guards, cancellation, history ordering and session handoff')

# P7: current-session identity remains evaluated under repository locks/at enqueue.
assert 'HistoryMedia media,double position,BooleanSupplier current' in historyRepo and '!current.getAsBoolean()' in historyRepo
assert 'HistoryMedia current=active.get()' in historyRepo and 'HistoryScopePolicy.suppressDelete' in historyRepo and 'HistoryScopePolicy.suppressClear' in historyRepo
assert 'new HistoryRecorder(m,()->PlaybackService.currentMedia()==m)' in session and '!current.getAsBoolean()' in recorder
assert 'HistoryRepository.opened(app,current,position,()->PlaybackService.currentMedia()==current)' in opening
assert 'PlaybackService::currentMedia' in (java/'StoreHistoryAccess.java').read_text()
assert 'CoverLoader.bindCachedBili(image,cover)' in overlay and 'v.setImageBitmap(FeedCovers.get(BiliFeed.cover(raw)))' in covers
assert 'WebStreamDialog.showEpisode(host,media,e,host::openLink)' in overlay
assert 'PlayerSessionPort.AUDIO_ONLY' in picture and 'PlayerSessionPort.AUDIO_ONLY' in service
print('PASS P7 live history identity, cached previews and stable PiP action protocol')

# P8: account is revalidated after waiting for history/service and dynamic state follows settings.
assert opening.index('HistoryRecorder.afterPending') < opening.index('source.checkAccount()') < opening.index('PlaybackService.acceptShared')
assert 'resolvedX?XSessionStore.scope(app):BiliAccountStore.feedScope(app)' in resolution
assert 'if(PreferenceStore.VOICE_VOLUME.matches(key))refreshDynamicState();' in overlay
print('PASS P8 final account fence and live voice state')



# Build 154: list-specific translation prefs, shared probing and navigation gestures.
titles=(java/'TitleRepository.java').read_text();rows=(java/'PlatformVideoRows.java').read_text()
assert 'PREF+"."+list' in titles and 'enabled(c,list)' in titles and 'Change.TITLE_LIST' in titles
assert 'TitleRepository.enabled(host,titleScope)' in rows and 'new TitleRepository.Job(manual,titleScope)' in rows
assert 'if(!xSource()&&!biliFollowAccounts())subtitleChecks=new SubtitleFeedChecks' in feed and 'if(feedMode==null||subtitleChecks==null' not in feed
assert 'media.asrWindow()' in overlay and 'latestFrame.translatingRange' in overlay and 'actual=rows;linesAdapter.project()' in overlay
assert 'onTabReselected' in (java/'PlayerContentTabs.java').read_text() and 'UiStyle.scrollTop(pages[active])' in (java/'PlayerContentTabs.java').read_text()
assert 'setOnItemReselectedListener' in (java/'BrowsePanel.java').read_text()
assert 'a.recreate()' in (java/'UiAppearance.java').read_text()
print('PASS build 154 list-specific translation controls, shared subtitle checks, transcript activity and tab reselection')

# Build 155: stable projected badge/social state, native dialogs and direct vertical choice.
badges=(java/'SubtitleBadge.java').read_text();status=(java/'SubtitleStatus.java').read_text()
dialogs=(java/'UiDialogs.java').read_text();social=(java/'SocialRepository.java').read_text()
assert 'peekBadge(ref,hint)' in badges and 'source.crossed(none)' in badges
assert 'BADGE_MEMORY' in status and 'ref.account.equals(account(app,ref.id))' in status and 'subtitleRevision()' in status
assert 'dy<0?1:-1' in dialogs and 'bindChoiceSwipe' not in dialogs and 'ACTION_CANCEL' in dialogs
assert 'quickSwitch(title' in (java/'BrowsePanel.java').read_text()
assert 'if(value!=null)e.value=value' in social
assert 'case "subtitleTracks"' in overlay and 'subtitleTracks(PlayerMediaView media)' in (java/'BiliSource.java').read_text()
assert 'MaterialAlertDialogBuilder' in dialogs and 'BottomSheetDialog' in dialogs
print('PASS build 155 badge cache projection, social refresh retention, vertical selectors and CC track list')

# Build 156: original caption availability distinct from ASR, new player sheets and scoped feed projections.
assert 'validateTimeline(result,duration,progress)' in bili and 'Timeline API' in bili
assert 'state==BiliSubtitle.Availability.NONE||now-time<=HAS_TTL' in status and 'microphone.setTextColor(asr?Color.WHITE:inactive)' in badges
assert 'subtitle-status-v1' in (java/'FeedCache.java').read_text() and 'cidKey(scope,i.cid)' in status
assert 'known.state==BiliSubtitle.Availability.NONE)return known.playbackHint()' in bili
assert 'if(track.isEmpty())return resolveSubtitles(identity' in bili
assert 'dy<0&&Math.abs(dy)>Math.abs(dx)&&!target.canScrollVertically(-1)' in sheet
assert 'nestedTouch=true;setDraggable(false)' in sheet and 'super.onStopNestedScroll' in sheet
assert 'text.performClick();return true' in overlay and 'transcriptSelection!=null||transcriptTouch' in overlay
assert 'new io.nmd29.wvttsbridge.catalog.VideoRows(host,VideoLayout.LIST' in overlay
assert 'stickyActions' in overlay and 'contentTabs.barVisible(false)' in overlay and 'sheetMode=SheetMode.PAGE' in overlay
assert 'source.replies(id,selectedRoot,next,offset)' in (java/'CommunityPanel.java').read_text()
assert 'authorChip(' in feed and 'authorCacheKey()' in feed
assert 'searchHistory()' in xp and 'updateSearchVisibility()' in xp
assert 'translation.setTextColor(translated?Color.WHITE:inactive)' in badges
assert 'result=(result&~NO_CC)|CC|RAW_CC' in status
assert 'reload();adapter.refreshSubtitleBadges(list)' in history and 'if(badgeIdentityChanged)adapter.refreshSubtitleBadges(list)' in history
assert 'AsrCacheFiles.migrate(legacy(c),persistent(c))' in vad_cache and 'new File(c.getFilesDir(),AsrCacheFiles.DIRECTORY)' in vad_cache
print('PASS build 162 persistent ASR and independent cache-backed thumbnail states')
print('PASS build 156 API timeline, confirmed CC cache, separate sheets, reply threads and feed projections')

# Separate CC display and ASR processing controls on both surfaces.
assert 'PlayerUiState.showAsr(media.originalSubtitleState(),media.asrSelected())' in overlay
assert 'transcriptAsr.busy(asrEnabled&&asrBusy)' in overlay and 'subIcon.busy(showCaptions&&ccPending)' in overlay
assert 'transcriptSource.crossed(!layer||!sourceActive)' in overlay
assert 'media.selectedSubtitleChoice=choice;media.activeSubtitleTrack=track.track' in (java/'SubtitlePipeline.java').read_text()
assert 'track.name.equals(choice)' in (java/'SubtitleApiDialog.java').read_text()
assert 'SettingsUi.menuCard(tracks' in (java/'SubtitleApiDialog.java').read_text()
print('PASS conditional separate CC and ASR controls, independent loading, source choice')

# Build 160: valid empty source, unknown availability, actual counts and details sheet.
pipeline=(java/'SubtitlePipeline.java').read_text()
assert 'if(!"none".equals(lang))config.language(lang)' in pipeline
assert 'expected.originalSubtitleState!=2&&!expected.selectedAsr' in pipeline
assert 'media.originalSubtitleState()==0&&!media.asrSelected()' in overlay
assert 'detailTitle.setMaxLines(2)' in overlay and 'SheetMode.DETAILS' in overlay
assert 'social.compact(avatar,share,media.likes())' in overlay
assert 'playback.translatingRange(),playback.rowCount(id)' in session
assert 'cueCountText(f)' in overlay and 'countText(media.replies())' in overlay
print('PASS build 160 subtitle source sentinel, manual ASR, compact details and actual counts')

# Build 168: preserve build 166/167 UI contract and complete DURL timeline.
appearance=(java/'UiAppearance.java').read_text()
icons=(java/'PlayerIconButton.java').read_text()
native=(java/'NativeMedia.java').read_text()
source=(java/'BiliSource.java').read_text()
assert 'PlayerUiState.showTranscriptSync(' in overlay and '&&!follow&&offset' not in overlay
assert 'child.getLocalVisibleRect(visibleRect)' in overlay and 'linesList.addOnLayoutChangeListener' in overlay
assert 'transcriptSync.setText("Đồng bộ với video")' in overlay and 'transcriptSync.setIcon(' not in overlay
assert 'follow=true;lastActive=-2;' in overlay and 'linesList.smoothScrollToPositionFromTop(offset,y,300)' in overlay
assert 'if(!selected.segments.isEmpty())return false;' in (java/'PlaybackSession.java').read_text()
assert 'if(multiDurl(result))throw' in source and 'orderedDurl(durl)' in source
assert '.append(",0,").append(java.math.BigDecimal.valueOf(part.duration)' in native
assert 'UiAppearance.drawable(getContext(),key,crossed)' in icons and 'if(crossed){paint.setStyle' not in icons
assert 'id.equals("pinyin")?"icon":"text"' in appearance
assert all(label in appearance for label in ('Icon theo trạng thái','Cách hiển thị nút','Kích thước và kiểu chữ','Chuyển động')) and 'Tùy chỉnh từng icon / chữ / animation (JSON)' not in appearance
assert 'settings.platform(xPlatform,webPlatform)' in (java/'BrowsePanel.java').read_text()
print('PASS build 168 transcript visibility, no segmented re-request, explicit EDL and retained appearance/platform fixes')

# Build 169: single DURL with matching playurl duration is verified by MPV,
# not rejected on advisory piece length; panel content tracks visible bottom.
sheet_host=(java/'PlayerSheetHost.java').read_text()
assert 'onSlide(View view,float offset){updateBodyViewport();}' in sheet_host
assert 'body.setPadding(0,0,0,inset)' in sheet_host and 'super.onLayout(changed,l,t,r,b);updateBodyViewport();' in sheet_host
assert 'int offset=syncTranscriptOffset(),first=' in overlay and 'PlayerUiState.cueAtOrBefore(' in overlay
assert 'metadata đoạn lệch · kiểm tra thời lượng thực tế bằng MPV' in source and 'Math.abs(play-expected)<=3' in source
assert 'if(selected.audio.isEmpty()&&!media.isWeb&&!media.isX)return false;' in (java/'PlaybackSession.java').read_text()
print('PASS build 169 actual sheet viewport, gap sync, and deferred single DURL validation')

# Shared inactive tint, one glyph owner and stable speed slot across display modes.
style=(java/'UiStyle.java').read_text()
text_button=(java/'AppearanceTextButton.java').read_text()
assert 'public static int inactive(Context c)' in style and 'UiStyle.inactive(getContext())' in icons
assert 'titleIcon.crossed(!busy&&(!available||originalTitle))' in overlay
assert 'off?UiStyle.inactive(getContext()):UiStyle.accent(getContext())' in text_button
assert 'setIconGravity(ICON_GRAVITY_TEXT_START)' in text_button and 'setIcon(custom)' in text_button
assert 'MeasureSpec.makeMeasureSpec(resolveSize(width,w),MeasureSpec.EXACTLY)' in text_button
assert 'getPaint().measureText(rate)' in text_button and '"1.75×"' in text_button
assert 'CharSequence value()' in text_button and 'void setValue(CharSequence next)' in text_button
assert '"icon".equals(mode)?"":value' in text_button and 'setContentDescription(' in text_button
for name in ('pinyin','playback_speed','video_quality'):
    path=root/'android-tts-bridge/app/src/main/res/drawable'/('glyph_'+name+'.xml')
    assert path.is_file() and ('R.drawable.glyph_'+name) in text_button
assert 'super.onDraw(c)' not in icons
print('PASS neutral inactive titles/Pinyin, single glyph and stable rate slot wiring')

assert '((VideoListItem)data).durationLabel()' in (java/'ThumbnailStatus.java').read_text()
assert 'data instanceof WatchEntry&&((WatchEntry)data).duration>0' in (java/'ThumbnailStatus.java').read_text()
assert 'bindTiming((Card)((Row)row).getChildAt(logical%layout.columns),logical,text)' in videoRows
assert 'card.status.bindDuration(duration,badge)' in videoRows
assert 'card.watched.setProgress(Math.max(0,Math.min(100,watched)))' in videoRows
assert 'watched.setIndicatorTrackGapSize(0)' in videoRows and 'watched.setTrackStopIndicatorSize(0)' in videoRows
assert 'watched.setTrackCornerRadius(0)' in videoRows and 'new FrameLayout.LayoutParams(-1,dp(3),Gravity.BOTTOM)' in videoRows
assert 'UiStyle.thumb(coverFrame)' in videoRows and 'public static void thumb(View v)' in style and 'v.setClipToOutline(true)' in style

print('PASS watched/X thumbnail duration and in-place history row update wiring')

assert 'is_upower_exclusive' in source and 'is_upower_preview' in source and 'is_upower_play' in source
assert 'if(!full&&!trial)throw new IOException' in source and 'previewLength(result,duration)' in source
assert 'if(!exclusive)early.accept(subtitleIdentity(route,meta))' in source
assert 'meta.put("preview",true).put("fullDuration",meta.getDouble("duration")).put("duration",length).put("expected",length)' in source
assert 'if(media.preview())return false;' in session and '!media.matches(duration)' in session
assert 'media.preview()||media.videoId()==null' in (java/'HistoryRepository.java').read_text()
assert '!data.getJSONObject("metadata").optBoolean("preview")' in resolution
assert 'metadata").optBoolean("preview")' in (java/'SubtitleCache.java').read_text()
print('PASS exclusive preview uses validated playable timeline and protects full history/cache')

# Fixed badge slots, confirmed absence, shared overlay and independent coverage.
assert 'icons.addView(source' in badges and 'icons.addView(translation' in badges and 'icons.addView(microphone' in badges
assert 'noCc.setVisibility(none?VISIBLE:GONE)' in badges and 'bili&&(flags&SubtitleStatus.NO_CC)' in badges
assert 'microphone.progress(asr?coverage:-1)' in badges and 'AsrSegmentCache.badge(' in status
assert 'c.drawArc(bounds,-90' in icons and 'PlayerIconButton.MORE' in history
assert 'new ThumbnailStatus(host)' in videoRows and 'cards.compactCard(old,index)' in shelf
assert 'UiAppearance.roundSubtitleBadge(getContext())' in icons and '"pie".equals(UiAppearance.badgeProgressStyle(getContext()))' in icons
assert 'perimeter(outer,x,y,half,radius)' in icons and 'perimeter(inner,x,y,half-inset,Math.max(0,radius-inset))' in icons
assert 'Path contour=fill?outer:inner' in icons and 'PathMeasure measure=fill?outerMeasure:innerMeasure' in icons
assert 'measure.getSegment(0,measure.getLength()*progress/100f,partial,true)' in icons and 'if(fill){partial.lineTo(x,y);partial.close();}' in icons
assert 'if(progress==0)return;' in icons and 'if(progress>=100){c.drawPath(contour,paint);return;}' in icons
assert 'bounds.setMarginStart(dp(3))' in badges and 'icons.addView(source,badgeBounds(false))' in badges and 'icons.addView(translation,badgeBounds(true))' in badges and 'icons.addView(microphone,badgeBounds(true))' in badges
assert 'super(context);setOrientation(VERTICAL);setGravity(Gravity.CENTER);' in badges and 'super(context);setOrientation(VERTICAL);setGravity(Gravity.CENTER);setBackground' not in badges
assert 'translated?SubtitleStatus.progress(flags):-1' in badges and 'asr?coverage:-1' in badges
assert 'percentText' not in badges and 'translatedNumber' not in badges and 'asrNumber' not in badges
assert 'public void refreshAppearance(){apply(lastFlags);source.invalidate();translation.invalidate();microphone.invalidate();}' in badges and 'super.onAttachedToWindow();refreshAppearance();' in badges
assert 'if(v instanceof SubtitleBadge)((SubtitleBadge)v).refreshAppearance()' in appearance
assert 'j.put("badgeProgress",AppearanceProfile.BADGE_PROGRESS[i])' in appearance and 'previewChoices(a,"Tiến độ badge phụ đề"' in appearance
assert 'j.put("badgeShape",AppearanceProfile.BADGE_SHAPES[i])' in appearance and 'previewChoices(a,"Hình dạng badge phụ đề"' in appearance

assert 'media.preview()||epoch!=generation' in vad_cache and 'AsrCoverage.percent(bounds,duration)' in vad_cache
print('PASS consistent thumbnail overlay and independent ASR duration progress')

# Settings route is independent of catalogue browsing and uses a fixed toolbar.
assert 'settings.root.getParent()!=content' in browse and 'searchOpen()||inSettings?View.GONE:View.VISIBLE' in browse
assert 'SettingsUi.toolbar(a,"Cài đặt",this::back)' in general and 'filterSettings(s.toString())' in general
assert 'SettingsUi.screen(this,scroll' in (java/'RuntimeManagerActivity.java').read_text() and 'SettingsUi.screen(' not in (java/'AsrModelOptions.java').read_text()
assert 'public static MaterialAlertDialogBuilder form(Activity owner)' in dialogs
print('PASS personal/settings split, fixed headers, real search and native subpages')

assert 'visible.get(index)' in dialogs and 'previewAction' in dialogs and 'Chọn và nghe thử' in dialogs
assert 'TtsChoices.voices(a,this::refresh,preview)' in general and 'miniSample.setLayoutParams(sample)' in general
assert 'filtered.get()' in choices and 'Chỉ lỗi' in choices
assert 'XAccountOptions.settings(a,this::refresh)' in general
print('PASS native filtered choice and select-and-preview wiring, settings previews and diagnostics')

assert 'navFrame.getVisibility()!=View.VISIBLE?0:' in browse and 'view.post(()->chromeChanged.run())' in browse
assert 'browse.onChromeChanged' in main and 'if(closed||!mini||shell==null)return;if(playerInitialized)layoutMode()' in overlay
print('PASS mini-player geometry follows hidden/restored browse chrome without session changes')

# Build 172: shared settings geometry, single-phase forms and compact controls.
settings_ui=(java/'SettingsUi.java').read_text()
browse_header=(java/'BrowseHeader.java').read_text()
history_options=(java/'HistoryOptions.java').read_text()
tts_preview=(java/'TtsPreview.java').read_text()
form=dialogs.split('public static MaterialAlertDialogBuilder form(Activity owner)',1)[1].split('public static boolean show',1)[0]
assert 'SettingsUi.toolbar(owner,' in form and 'SettingsUi.prepareContent(view)' in form
assert 'w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.MATCH_PARENT)' in form and 'setOnShowListener' not in form
assert 'windowIsFloating">false' in (Path(__file__).resolve().parents[1]/'android-tts-bridge/app/src/main/res/values/bili_material.xml').read_text()
assert 'body.setBehavior(value?null:new AppBarLayout.ScrollingViewBehavior())' in browse_header
assert 'SettingsUi.contentPadding(body,extraBottom)' in general and 'settings.contentInset(' in browse
assert 'prepareContent(scroll)' in settings_ui and 'saveHistory=HistoryOptions.addTo(target)' in general
assert 'HistoryRepository.setEnabled(host,on)' in history_options and 'UiDialogs.alert(host)' in history_options and 'UiDialogs.form' not in history_options
assert 'setSingleChoiceItems(MERGE_STYLES,current.mode' in general and 'chooseMergeCustom(current)' in general
assert 'UiDialogs.sheet(a,"Gộp câu TTS · Tùy chỉnh"' in general and 'UiDialogs.form(a).setTitle("Gộp câu TTS")' not in general
print('PASS shared settings geometry and compact history/merge controls')
assert 'PREVIEW_LABELS={"Tiếng Việt","Tiếng Anh","Ký tự đặc biệt","Văn bản hỗn hợp"}' in general
assert 'previewIcon.appearanceId("tts")' in general and 'previewIcon.busy(synthesizing)' in general and 'play.accept(previewText())' in general
assert 'voicePreview.onState(previewState->home.previewState(' in main and 'if(voicePreview.active()){stopVoicePreview()' in main
assert 'host.runVoicePreview(text,this::previewMessage)' in overlay
assert 'previewPiper(voice,speaker,text):previewAndroid(pkg,voice,text)' in tts_preview
assert 'String.valueOf(speaker),text)' in tts_preview and 'cacheKey(t,pkg,voice,"vi-VN",text)' in tts_preview
assert 'synthesizePrepared(model,text,speaker)' in tts_preview and 'synthesizeToFile(text,' in tts_preview
assert 'ticket!=generation' in tts_preview and 'output.hasCue(-1)' in tts_preview and 'state(State.IDLE)' in tts_preview
print('PASS editable TTS samples, exact-text cache identity and stop/restart lifecycle wiring')

assert tts_preview.index("text=piper.spoken(model,text)") < tts_preview.index('CueContext.hash("piper-pcm16-v1"')
assert "synthesizePrepared(model,spoken(model,text),speaker)" in piper
synthesis=(java/"SpeechSynthesis.java").read_text()
assert synthesis.index("text=piper.spoken(model,text)") < synthesis.index('CueContext.hash("sherpa-piper-v1"')
assert "piper.synthesizePrepared(model,text,speaker)" in synthesis
print("PASS Piper normalization shared by preview, model test and playback; cache uses prepared text")

assert 'ViSpeech.normalize(text,speechLexicon())' in piper and 'NghiLexicon.load(words,acronyms)' in piper
assert 'getAssets().open("nghitts/non-vietnamese-words.csv")' in piper
assert (root/'android-tts-bridge/app/src/main/assets/nghitts/LICENSE.txt').is_file()
print("PASS native offline NghiTTS wiring and source license")

if len(sys.argv)>1:
    with zipfile.ZipFile(sys.argv[1]) as apk:
        for filename in ("non-vietnamese-words.csv","acronyms.csv","LICENSE.txt","NOTICE.txt"):
            asset="assets/nghitts/"+filename
            assert apk.read(asset)==(root/"android-tts-bridge/app/src/main"/asset).read_bytes(),asset
    print("PASS exact packaged NghiTTS dictionaries and attribution")

# Native settings appearance: a single inline page, registry-backed symbols, explicit sheet theme.
settings_ui=(java/'SettingsUi.java').read_text();appearance=(java/'UiAppearance.java').read_text();home=(java/'HomePanel.java').read_text();style=(java/'UiStyle.java').read_text()
assert 'UiAppearance.populate(a,target)' in home and 'row("Theme & Icon"' not in home
assert 'appearanceId(symbol)' in settings_ui and 'appearanceId("chevron")' in settings_ui
assert 'BiliMaterialDark:R.style.BiliMaterialLight' in style
assert 'materialMatches(owner,dark)' in style and 'setItemActiveIndicatorColor' in style
assert 'UiStyle.navigation(navFrame,a)' in browse
assert 'UiStyle.tintWidget(openingSpinner)' in overlay
assert 'paletteFor(UiStyle.dark(c)' in appearance
assert 'restoreSettingsRoute(state.getString("settingsRoute"))' in main
assert 'setNavigationBarColor(UiStyle.surface(owner))' in (java/'UiDialogs.java').read_text()
assert 'withOverrides(csv)' in (java/'PiperRuntime.java').read_text() and 'SpeechTextOptions.dictionary(a,samplePreview)' in home
print('PASS native appearance page, unified symbols, sheet theme, speech-only custom dictionary')

# Every built-in pack supplies the semantic settings symbols; no runtime network fetch.
import json
import xml.etree.ElementTree as ET
asset_root=root/'android-tts-bridge/app/src/main/assets/iconpacks'
for pack in ('material-rounded','material-outlined','material-sharp','lucide'):
    pack_dir=asset_root/pack
    manifest=json.loads((pack_dir/'manifest.json').read_text())
    for id in 'storage runtime appearance diagnostics about theme icon_pack motion preset import export chevron dictionary reset typography save'.split():
        path=manifest['icons'][id]
        svg=ET.parse((asset_root if path.startswith('shared/') else pack_dir)/path).getroot()
        assert svg.tag.endswith('svg') and len(svg)>0,(pack,id)
        for part in svg:
            assert part.tag.rsplit('}',1)[-1] in ('path','circle','ellipse','rect','line','polyline','polygon'),(pack,id)
            assert not any(k in part.attrib for k in ('transform','style','href')),(pack,id)
print('PASS 64 offline semantic SVG assets and pack manifests')

# Focused appearance previews: local candidate profiles and actual native controls.
preview=(java/'AppearancePreview.java').read_text()
assert 'previewChoices' in appearance and 'card.preview(sample.apply(i))' in appearance
assert 'AppearancePreview.sample(previewContext' in appearance and 'draftSample(a,sampleBox,draft,key)' in appearance
assert 'class PreviewContext extends ContextWrapper' in appearance and 'p==null?active:p.profile' in appearance
assert 'Xem trước giao diện' not in appearance and 'new AppearancePreview(' not in appearance
assert all(marker in preview for marker in ('new PlayerIconButton(', 'new AppearanceTextButton(', 'new SubtitleBadge(', 'new MaterialCardView(', 'UiAppearance.previewFade(', 'SettingsUi.label'))
assert all(marker in appearance for marker in ('"theme"','"pack"','"button:"','"icon:"','"color:"','"badgeShape"','"badgeProgress"','"loadingStyle"'))
assert 'UiAppearance.navigationIcon(a,index)' in browse and 'setItemIconSize(dp(UiAppearance.iconDp(a)))' in browse
assert 'public void preview(boolean noOriginal,int asrPercent,int translatedPercent)' in badges
assert not any(marker in preview for marker in ('PlaybackService.', 'PlaybackSession', 'MediaOpenCoordinator', 'SubtitleStatus.badges', '.bind(', 'CoverLoader', 'PreferenceStore', 'startActivity(', 'http://', 'https://'))
print('PASS isolated per-setting native previews and real icon/state wiring')
# Build 176: choice cards, compact sheets, grouped quick controls and right-side landscape sheet.
settings_ui=(java/'SettingsUi.java').read_text()
assert 'class MenuCard extends MaterialCardView' in settings_ui
assert 'setChecked(choice&&selected)' in settings_ui and 'setStrokeColor(choice&&selected?' in settings_ui
assert 'SettingsUi.MenuCard' in dialogs and 'new GridLayoutManager(c,columns)' in dialogs
assert 'LayoutParams(-1,-2));dialog.setContentView(root)' in dialogs and 'setMaxHeight(max)' in dialogs
assert '.columns(4).setSingleChoiceItems' in overlay and '.columns(3).setSingleChoiceItems' in overlay
assert '.refreshAction(session.failed()?' in overlay
assert 'new FrameLayout.LayoutParams(sidePaneWidth(w),-1,Gravity.RIGHT)' in overlay
assert 'sheet.setSidePane(side)' in overlay and 'sheet.isExpanded()&&!sheet.isSidePane()' in overlay
assert 'behavior.side(value)' in sheet_host and 'if(!side&&!selection&&nestedTouch' in sheet_host
assert 'setTickVisible(false)' in (java/'UiStyle.java').read_text()
assert 'SettingsUi.menuCard' in appearance and 'void preview(View sample)' in settings_ui
print('PASS Build 176 shared cards, compact menus, grid selectors and landscape side-pane wiring')

# Build 177: shared card renderer, native refresh threshold, stable MPV viewport and retained side panel.
assert 'bindCard(card,index)' in videoRows and 'new Card(VideoLayout.GRID)' in videoRows
assert 'HistoryViewModel.cardSummary' in history and 'layout,144,81,3,15,false' in history
assert 'cards.refreshCompactBadge' in shelf and 'new ThumbnailStatus' not in shelf
assert 'watchHistory.read(target,' in rows and 'token!=watchGeneration' in rows
assert 'badge.preview(false,63,74)' in preview and 'VideoRows.appearanceSample' not in preview
refresh=(java/'ThresholdRefreshLayout.java').read_text()
assert 'extends SwipeRefreshLayout' in refresh and 'super.dispatchTouchEvent(e)' in refresh and 'getProgressViewEndOffset()-getProgressCircleDiameter()' in refresh
assert 'UiStyle.accent(getContext()):UiStyle.inactive(getContext())' in refresh and 'UiStyle.refreshLayout(a)' in history
assert 'VideoSurfaceState.presentationBuffer' in overlay and 'videoArea.bufferWidth>0' in overlay
assert 'GesturePolicy.sidePaneAxis' in overlay and 'GesturePolicy.sidePaneCommit' in overlay
assert 'sidePanelHidden=!open' in overlay and 'View.INVISIBLE:View.VISIBLE' in overlay
assert 'transcript.setTranslationX(offset);sheet.setTranslationX(offset)' in overlay
print('PASS Build 177 shared cards, native pull threshold, stable buffer and retained landscape swipe')
hub=(java/'RuntimeManagerActivity.java').read_text()
manager=(java/'ModelManager.java').read_text()
assert 'refreshTheme()' in hub and 'UiStyle.refreshPalette' in hub and 'UiAppearance.refreshRetainedPalette' in style
assert 'colorSurfaceContainer' in style and 'calculateContrast(foreground,container)' in style
assert 'TabLayout' in hub and 'new String[]{"TTS","Dịch","ASR","Runtime"}' in hub
assert 'ModelManager.entries(this,page)' in hub and 'item.matches(search,installedOnly)' in hub
assert 'ModelMemory.show(this)' not in hub and 'ModelMemory.show(a)' not in home and 'RuntimeAccess.beginMutation' in hub
assert 'AsrModels.entries(c)' in manager and 'PiperModels.list(c)' in manager
assert 'piperOptions.open(item.id)' in hub and 'asrOptions.open(item.id)' in hub
assert 'openDetails(' not in hub and 'putExtra("modelId",id)' not in hub
for detail in ['PiperModelOptions.java','AsrModelOptions.java']:
    source=(java/detail).read_text()
    assert 'extends Activity' not in source and 'SettingsUi.screen(' not in source
assert 'piperOptions.result(code,result,data)' in hub and 'piperOptions.destroy()' in hub and 'asrOptions.destroy()' in hub
assert 'piperOptions.pause()' in hub and 'piperOptions.resume()' in hub
assert 'asrOptions::configure' in hub and 'asrOptions::chooseLanguage' in hub
assert 'TranslationModels.entries(this)' in hub and 'SharedOrtPack.supported(this)' in hub
print('PASS unified model hub routes, shared inventory, existing mutation gates')

mt_registry=(java/'TranslationModels.java').read_text()
mt_runtime=(java/'TranslationRuntime.java').read_text()
mt_pack=(java/'SharedOrtPack.java').read_text()
mt_loader=(java/'SherpaLoader.java').read_text()
assert 'REGISTRY' in mt_registry and 'if(ready(c,entry.id))result.add(entry)' in mt_registry
assert 'PiperModels.sha(out)' in mt_registry and 'ATOMIC_MOVE' in mt_registry
assert 'shared-ort-manifest.json' in mt_pack and 'PiperModels.sha' in mt_pack
assert 'sharedFailed=true' in mt_loader and 'AsrRuntime.file' not in mt_loader
assert 'nativeInfer(handle,input,active)' in mt_runtime and '45,TimeUnit.SECONDS' not in mt_runtime and 'static synchronized void warm' in mt_runtime
assert 'TranslationModels.selectable(a)' in (java/'TtsChoices.java').read_text()
assert 'offline.translate(settings.offlineModel,line,active)' in (java/'Softsub.java').read_text()
bridge=(root/'tools/offline-mt/bridge.cpp').read_text()
assert 'SetIntraOpNumThreads(2)' in bridge and 'ORT_SEQUENTIAL' in bridge and 'allow_spinning' in bridge
assert 'past_kv' in bridge and 'cross_kv' in bridge and 'current();' in bridge
print('PASS optional shared ONNX runtime, verified model registry and serialized Hachimi2 subtitle adapter')

# Build 179: read-only storage estimates and complete-set shared-runtime compatibility.
assert 'clearTranslation()' not in storage and 'clearAsr()' not in storage and 'clearLog()' not in storage
assert 'disk.clearAudio();disk.clearSamples();FeedCache.clearAll(app);subtitles.clear()' in storage
assert 'RuntimeAccess.beginMutation' in storage and 'RuntimeAccess.endMutation()' in storage
assert 'shared-ort-compat-178.json' in mt_pack and '!matchesCurrent&&!matchesPrevious' in mt_pack
assert 'public static boolean ready(Context c)' in mt_loader
print('PASS automatic model/cache maintenance and preserved Build 178 runtime hashes')

assert 'b.setIconTint(foreground)' in style and 'UiStyle.action(c)' in (java/'RecentShelf.java').read_text()
assert 'bar.setTabTextColors(UiStyle.dark(c)' not in (java/'PlayerContentTabs.java').read_text()

# Shared palette: ordinary actions never pick the Material system primary independently.
assert 'setTextColor(UiStyle.accent(c));setRippleColor(UiStyle.actionRipple(c))' in icons
assert 'rebindDefaultAccent()' in icons and 'defaultAccent=false' in icons
assert 'public static MaterialButton primaryAction(Context c)' in style and 'public static MaterialButton textAction(Context c)' in style
assert 'b.setTag(R.id.bili_button_role,"primary")' in style and 'UiAppearance.onPrimary(c)' in style
assert 'b.setBackgroundColor(android.graphics.Color.TRANSPARENT);b.setTag(R.id.bili_button_role,"text")' in style
assert 'public static MaterialSwitch switchControl(Context c)' in style and 'sw.setThumbTintList' in style and 'sw.setTrackTintList' in style
assert 'public static MaterialCheckBox checkControl(Context c)' in style and 'check.setButtonTintList' in style
for native_source in java.root.rglob('*.java'):
    if native_source.name=='UiStyle.java':continue
    assert not re.search(r'new\s+(?:[\w.]+\.)?(?:MaterialButton|MaterialSwitch|MaterialCheckBox)\s*\(',native_source.read_text()),native_source
assert 'slider.setTrackInactiveTintList' in style and 'slider.setHaloTintList(actionRipple(c))' in style
assert 'alert.getButton(which)' in style and 'button.setTextColor(actionColors(a,accent(a)))' in style
assert 'UiAppearance.color(c,"error",color(c' in style
assert 'PaletteBinding implements View.OnAttachStateChangeListener' in appearance and 'if(revision!=UiAppearance.revision(v.getContext()))recolor(v,applied,colors(v.getContext()))' in appearance
assert 'UiStyle.retainPalette(this);for(View page:pages)UiStyle.retainPalette(page)' in (java/'PlayerContentTabs.java').read_text()
assert 'UiStyle.retainPalette(view)' in (java/'ExplorePanel.java').read_text() and 'UiStyle.retainPalette(root)' in general
# Search: one accessible clear icon, no filled glyph/text buttons and no network submission on clear.
explore=(java/'ExplorePanel.java').read_text()
assert 'PlayerIconButton back=icon(PlayerIconButton.BACK' in explore and 'PlayerIconButton remove=icon(PlayerIconButton.CLOSE' in explore
assert 'button("‹"' not in explore and 'button("×"' not in explore
assert 'row.addView(UiStyle.clearableSearch(handle)' in explore
assert 'public static FrameLayout clearableSearch(EditText field)' in style
clear=style.split('public static FrameLayout clearableSearch(EditText field)')[1].split('public static void searchToggle')[0]
assert 'PlayerIconButton.CLOSE,"Xóa nội dung tìm kiếm"' in clear and 'boolean visible=field.length()>0' in clear
assert 'field.setText("");field.setError(null);field.requestFocus()' in clear and 'field.setPaddingRelative(start,top,padding,bottom)' in clear
assert 'search()' not in clear and 'setVisibility(target)' in clear
assert 'FrameLayout box=clearableSearch(field);row.addView(box' in style
assert 'UiStyle.clearableSearch(settingsSearch)' in general and 'UiStyle.searchToggle(a,bar,search)' in history
assert 'UiStyle.searchToggle(host,transcriptHeader,search)' in overlay
assert 'UiStyle.clearableSearch(query)' in (java/'RuntimeManagerActivity.java').read_text() and 'UiStyle.clearableSearch(query)' in (java/'PiperModelOptions.java').read_text()
assert 'UiStyle.clearableSearch(search)' in (java/'TranslationOptions.java').read_text()
assert 'UiStyle.retainPalette(this);horizontal=mode==VideoLayout.LIST' in videoRows
print('PASS shared live palette, detached page rebind and clearable native search')


# Shared runtime only: one source, no legacy installers, SenseVoice and VAD remain.
import json
asr_config=(java/'AsrConfig.java').read_text()
asr_engine=(java/'AsrRecognizer.java').read_text()
asr_runtime=(java/'AsrRuntime.java').read_text()
catalog=json.loads((root/'android-tts-bridge/app/src/main/assets/asr-models.json').read_text())
assert [pack['id'] for pack in catalog]==['sensevoice-int8']
assert 'HuggingFaceModels.isTiny(p.getString' in asr_config and ':MODEL' in asr_config and 'defaultLanguage(previous,mode)' in asr_config
assert '.remove("asrClassifier")' in asr_config and 'putString("asrLanguage",config.language)' in asr_config
assert 'getSenseVoice()' in asr_engine and 'OnlineRecognizer' not in asr_engine
assert not (root/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/subtitle_asr/AsrClassifier.java').exists()
assert not (root/'android-tts-bridge/app/src/main/assets/ced-audioset-labels.csv').exists()
assert 'SherpaLoader.ready(c)' in asr_runtime and 'SherpaLoader.ready(c)' in mt_runtime
assert 'SherpaLoader.prepare(c)' in mt_runtime and 'SharedOrtPack.verify(c)' in mt_loader
assert 'System.load(path)' not in mt_loader and 'staticInstalled' not in asr_runtime
assert 'removeSherpa' not in memory and 'downloadCed' not in asr_options and 'downloadRuntime' not in asr_options
assert 'new ModelEntry("sherpa"' not in hub
ci=(root/'.github/workflows/build-base.yml').read_text()
ci_mode=(root/'tools/ci-mode.sh').read_text()
assert not (root/'.github/workflows/verify-packages.yml').exists()
assert 'feature/unified-model-manager' in ci and 'review/v0.13.8-packages' in ci
assert '[build-apk]' in ci_mode and 'COMPILE_ONLY=1' in ci
assert "steps.mode.outputs.mode == 'verify'" in ci and "steps.mode.outputs.mode == 'build'" in ci
assert ci.count('bash tools/test-jvm-policies.sh')==1
assert ci.count('node --test tests/native-handoff-test.mjs')==1
assert 'Upload signed APK only' in ci and 'Upload matching source only' in ci
print('PASS single shared native runtime, retired ASR paths, preference/cache preservation and code-only CI')


# Direct settings forms retain existing validation, lifecycle and save callbacks.
translation_options=(java/'TranslationOptions.java').read_text()
speech_options=(java/'SpeechTextOptions.java').read_text()
assert 'UiDialogs.alert(a).setTitle(preset?' in translation_options
assert 'UiStyle.outlinedInput(box,label,value,hint,type)' in translation_options
assert 'UiDialogs.alert(a).setTitle("Xử lý văn bản")' in speech_options
assert 'SpeechTextRules.create(replace.isChecked(),r,o)' in speech_options
assert 'Settings.validateProfile(n,u,m,count)' in translation_options and 'NetworkCleanup.cancel(active.get())' in translation_options
assert 'UiDialogs.alert(host).setTitle("API nhận dạng")' in asr_options
assert 'UiDialogs.downloadProgress(host,p.name' in asr_options and 'UiDialogs.downloadProgress(host,"Silero VAD"' in asr_options
assert 'UiDialogs.downloadProgress(host,v.name' in (java/'PiperModelOptions.java').read_text()
assert 'if(!UiDialogs.show(owner,dialog)){cancel.run();return;}' in dialogs
assert 'cancel.run();status.setText("Đang hủy…")' in dialogs
print('PASS direct model menus, in-place forms, nonoverlapping API labels and parent lifecycle')


# Every application text field shares one creation/tint policy; Material alone owns its floating label.
input_style=(java/'UiStyle.java').read_text()
assert 'new androidx.appcompat.widget.AppCompatEditText(material(context))' in input_style
assert 'wrapper.setHint(label)' in input_style and 'wrapper.setPlaceholderText(placeholder' in input_style
assert 'field.setHint(' not in input_style[input_style.index('public static EditText outlinedInput'):input_style.index('private static ColorStateList inputStates')]
assert 'wrapper.setBoxStrokeColorStateList(inputStates' in input_style
assert 'if(v instanceof EditText)tintInput' in input_style
assert 'bili_rounded_input' in input_style and 'field.setBackgroundTintList(null)' in input_style
assert 'UiStyle.outlinedInput(box,"Base URL"' in asr_options
for source in (root/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge').rglob('*.java'):
    if source.name=='UiStyle.java':continue
    assert not re.search(r'new\s+(?:[\w.]+\.)?(?:EditText|AppCompatEditText|TextInputEditText|TextInputLayout)\s*\(',source.read_text()),source
print('PASS global native input factory, floating-label/placeholder ownership and live palette states')

# VietTiny is a separately downloaded, pinned optional model with a shared serial Sherpa session.
viet=(root/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/runtime/VietTinyModels.java').read_text()
viet_text=(root/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/runtime/VietTinyText.java').read_text()
assert 'builtin:viettiny' in viet and 'VOICE_COUNT=24, SAMPLE_RATE=24000' in viet
assert 'tts-models/"+ID' in viet and 'AsrRuntime.installed(c)' in viet
assert 'StandardCopyOption.ATOMIC_MOVE' in viet and 'PiperModels.sha(out)' in viet
assert 'job.check()' in viet and 'VietTinyText.validatePackage(lex,tokens)' in viet
assert 'letters.onnx' in viet and 'VietTinyRuntimePack.ready(c)' in viet
assert 'ViSpeech' not in viet_text and 'nativeOpen' in viet_text and 'nativeRead' in viet_text
assert 'frontend.close()' in piper and 'VietTinyRuntimePack.prepare(context)' in piper
assert 'cfg.setPhonemeCodepoints(new int[][]{sentence.phones})' in piper
assert 'sid+(sentence.english?VietTinyModels.VOICE_COUNT:0)' in piper
assert 'runVietTiny(voice,text,explicitPreview)' in piper and 'ensureVietTiny(!explicitPreview)' in piper
assert 'guard.exists()' in piper and 'guard.delete()' in piper
assert 'VietTinyModels.ID.equals(current.loaded)' in piper
assert 'VietTinyText.VERSION' in viet and 'alphabet::contains' in viet_text
print('PASS VietTiny optional model, pinned integrity, isolated cache, shared Sherpa worker and guarded multilingual inference')


# Build following 183: fixed contrast over dark video chrome; list metadata survives cached browse state.
player_renderer=(java/'PlayerUiRenderer.java').read_text()
player_preview=(java/'AppearancePreview.java').read_text()
for button in ('minimize','play','settingsIcon','subIcon','rotate','floatPlay','floatingClose','rateLabel','qualityLabel'):
    assert button+'.setTextColor(Color.WHITE)' not in overlay,button
assert 'if(registry==miniUi)b.setTextColor(UiStyle.accent(host));else b.setTextColor(Color.WHITE)' in player_renderer
assert 'share.setTextColor(UiStyle.text(host));share.setBackground(UiStyle.ripple(host,Color.TRANSPARENT,12))' in overlay
assert 'rateLabel.videoChrome(true)' in overlay and 'qualityLabel.videoChrome(true)' in overlay
assert 'rateLabel.refreshAppearance()' in overlay and 'qualityLabel.refreshAppearance()' in overlay
assert 'b.videoChrome(true)' in overlay and 'share.videoChrome(false)' in overlay
assert 'return crossed?VIDEO_INACTIVE:Color.WHITE' in icons
assert 'if(videoChrome){super.setTextColor(videoColor());return true;}' in icons
assert 'videoChrome&&!badgeStyle?videoColor()' in icons
assert 'videoChrome?android.graphics.Color.WHITE' in (java/'AppearanceTextButton.java').read_text()
assert 'if(!"pinyin".equals(id)){button.videoChrome(true)' in player_preview
assert '"Chia sẻ",UiStyle.text(owner),true' not in player_preview
snapshot=(java/'PlatformSnapshot.java').read_text()
feed=(java/'BiliFeed.java').read_text()
assert '.put(b.avatar).put(b.published)' in snapshot and 'r.optLong(10,0)' in snapshot
assert 'r.length()!=5&&r.length()!=8&&r.length()!=10&&r.length()!=11' in snapshot
assert 'compactViews(views)+" lượt xem"' in feed and 'publication(o)' in feed
assert feed.index('if(!author.isEmpty())parts.add(author);')<feed.index('if(views>=0)parts.add(compactViews(views)+" lượt xem");')<feed.index('if(!date.isEmpty())parts.add(date);')
assert 'detail.setMaxLines(2)' in videoRows
print('PASS fixed white video controls, themed content actions, independent floating inertia and compact views')

# Bilibili channel roster is independent of the dynamic video feed and is loaded on demand.
feed=(java/'PlatformVideoPanel.java').read_text()
community=(java/'BiliCommunity.java').read_text();catalog=(java/'PlatformCatalog.java').read_text();adapter=(java/'PlatformVideoRows.java').read_text()
assert '"/x/relation/followings"' in community and 'ownMid' in community and 'FOLLOWING_PAGE_SIZE=50' in community
assert 'BiliCookie.value(auth,"DedeUserID")' in bili and 'BiliCommunity.following(uid,page)' in bili
assert 'if(q.mode==CatalogMode.FOLLOWED_USERS)return bili.followedChannels' in catalog
assert 'showFollowedChannels()' in feed and 'CatalogMode.Platform.BILIBILI,CatalogMode.FOLLOWED_USERS,row->' in feed
assert 'items.isEmpty()&&!allChannels' in feed and 'setOnDismissListener(d->picker.close())' in feed
assert 'if(biliFollowAccounts())return false' in feed and 'authorEntries.put(key,row)' in feed and 'selectAuthor(key)' in feed
assert 'followedChannelPicker' in adapter and 'if(followedChannelPicker)return 0' in adapter
assert 'accountAvatar(){return followedChannelPicker;}' in adapter and 'if(avatar)UiStyle.avatar(image)' in videoRows
print('PASS Bilibili actual account-scoped following roster, on-demand native picker and video filter')

# Opening, expired/failed streams and explicit same-video retries share the mini presentation.
early=overlay.split('public void open(Intent intent, boolean started, boolean resumed)')[1].split('public boolean isMini()')[0]
assert early.index('preferences=new AndroidPreferenceStore(host)') < early.index('showOpening()')
opening_layout=overlay.split('private void layoutOpening(){')[1].split('private void completeOpening(){')[0]
ready_layout=overlay.split('private void layoutMode(){')[1].split('private static void setFrameBounds')[0]
assert 'mini?miniVideoParams(w,h)' in opening_layout and 'setFrameBounds(videoRoot,miniVideoParams(w,h))' in ready_layout
assert 'ViewGroup parent=floating?videoRoot:shell' in opening_layout
assert 'layoutEdgeHandle(w,h,floatingBounds(w,h))' in opening_layout and 'layoutEdgeHandle(w,h,floatingBounds(w,h))' in ready_layout
failure=overlay.split('public void failed(String reason)')[1].split('public void closeRequested()')[0]
assert 'setMini(' not in failure and 'cancelMiniMotion(' not in failure and 'updateMiniTransport()' in failure
assert 'if(floatingMini()){finger.cancel();return floating.onTouch(v,e);}' in overlay
assert 'floatHidden=false;layoutPresentation();animateMini(previous)' in overlay
assert 'cancelMiniMotion();layoutPresentation();animateMini(previous,Float.NaN,vx,vy)' in overlay
assert 'if(session.failed()||!session.ready()){updateMiniTransport();return;}' in overlay
assert 'if(mini&&session.failed()){retryWithQuality(session.qualityPreference());return;}' in overlay
assert 'if(!session.ready()&&!(mini&&session.failed()))return false' in overlay
assert 'host.retryPlayer(this,VideoOpenRequest.resume(media.videoId().url(),at>0?at:resumeAt))' in overlay
assert 'openLink(request,expected.captureMiniPresentation())' in main
assert 'player.restoreMiniPresentation(presentation);player.open(intent,started,resumed)' in main
assert 'floatY=state.y;miniScale=state.scale;openingPortrait=state.portrait' in overlay
assert 'mini=state.mini;transcriptShown=!mini;floatRight=state.right;floatHidden=state.hidden' in overlay
assert 'animateMini(previous);updateMiniTransport()' in overlay
loading_frame=(java/'LoadingVideoFrame.java').read_text()
assert 'drag.finish(event,true)' in loading_frame and 'finger.finish(event,videoRoot,true)' in overlay and 'if(commit)setMini(true,finger.x,finger.y)' in overlay
terminal=session.split('private void fail(String reason)')[1].split('public void saveHistory()')[0]
assert terminal.index('emit(l->l.failed(reason))') < terminal.index('HistoryRecorder.afterPending(()->PlaybackService.closeMedia(id))')
action=overlay.split('private boolean runUiAction(String action)')[1].split('case "back10"')[0]
assert 'if(!session.observes(observer))' in action and 'if(!session.failed())return false' in action
assert 'case "play":case "close":case "expand":case "minimize":case "settings":case "quality":case "recovery":break;' in action
assert 'if(!isAttachedToWindow()){drag.cancel();tracking=false;}' in loading_frame
print('PASS shared opening/failed/ready mini geometry, preserved retry pose and spring release velocity')

# Follow feed archive counts may be abbreviated upstream; all Bilibili cards share the formatter.
feed=(java/'BiliFeed.java').read_text()
assert 'parseViewCount(stat.opt("play"))' in feed and 'views(archive)' in feed
assert "suffix=='万'||suffix=='萬'?10_000" in feed and "suffix=='亿'||suffix=='億'?100_000_000" in feed
assert 'parseViewCount(counts.opt("play"))' in feed
assert 'BiliFeed.duration(o),"","",BiliFeed.views(o)' in (java/'BiliLibrary.java').read_text()
assert 'if(views>=0)parts.add(compactViews(views)+" lượt xem")' in feed
print('PASS following and saved video count extraction, shared compact labels and missing-count handling')

# A video card keeps its layout and width; only the shared thumbnail height follows the loaded image.
assert 'image=horizontal&&avatar?new ImageView(host):new AspectCover(host,avatar)' in videoRows
assert 'avatar?ImageView.ScaleType.CENTER_CROP:ImageView.ScaleType.FIT_CENTER' in videoRows
assert 'lp.width=width;lp.height=avatar?width:((AspectCover)image).heightForWidth(width)' in videoRows
assert 'drawable.getIntrinsicWidth()' in videoRows and 'drawable.getIntrinsicHeight()' in videoRows
assert 'VideoLayout.thumbnailHeight(width,iw,ih)' in videoRows
assert 'coverFrame.addView(status,new FrameLayout.LayoutParams(-1,-1))' in videoRows
print('PASS intrinsic video thumbnail aspect in all existing layouts, unchanged avatar and overlay geometry')

# Only portrait thumbnails in stacked cards move existing metadata on top of the image.
assert '!horizontal&&!avatar&&coverFrame.getVisibility()==VISIBLE&&((AspectCover)image).portrait()' in videoRows
assert 'coverFrame.addView(meta,bounds)' in videoRows and 'bounds.bottomMargin=dp(3)' in videoRows
assert '((ViewGroup)meta.getParent()).removeView(meta)' in videoRows and 'cover(index,card.image);card.syncPortraitInfo()' in videoRows
assert 'super.setImageDrawable(drawable);if(aspectChanged!=null)aspectChanged.run()' in videoRows
assert 'super.setImageBitmap(bitmap);if(aspectChanged!=null)aspectChanged.run()' in videoRows
assert 'lp.height=((AspectCover)image).heightForWidth(width)' in videoRows
assert 'status.inline(true)' in videoRows and 'meta.addView(status,0,new LinearLayout.LayoutParams(-1,-2))' in videoRows
assert 'status.inline(false)' in videoRows and 'coverFrame.addView(status,1,new FrameLayout.LayoutParams(-1,-1))' in videoRows
thumbStatus=(java/'ThumbnailStatus.java').read_text()
assert 'if(!inline||duration.getVisibility()!=VISIBLE||badge.getVisibility()!=VISIBLE)return' in thumbStatus
assert 'if(used>getMeasuredWidth())' in thumbStatus and 'resolveSize(Math.max(height,getMeasuredHeight()),heightSpec)' in thumbStatus
print('PASS portrait-only overlay: badges above metadata, narrow wrap, restored landscape/list and fixed image bounds')

# Inline view count icon keeps the count/date metadata and accessibility, and is reset on recycled rows.
assert 'card.bindMetadata(data,metadata)' in videoRows and 'viewCountIcon=null;' in videoRows
assert 'UiStyle.iconDrawable(host,"play",R.drawable.glyph_play)' in videoRows
assert 'new android.text.style.ImageSpan(viewCountIcon,android.text.style.ImageSpan.ALIGN_BASELINE)' in videoRows
assert 'detail.setText(label);detail.setContentDescription(metadata)' in videoRows
assert 'metadata.substring(0,at)' in videoRows and 'ImageSpan.ALIGN_BASELINE),at,at+1' in videoRows
assert 'viewCountIcon.setTint(viewCountTint)' in videoRows
assert 'portraitSpringHeight=-1;miniMotionGeneration++' in overlay
assert 'if(portraitSpringHeight>=0){settlePortraitViewport(portraitSpringFull,portraitCompact,0);return;}' in overlay
assert 'if(portraitSpringHeight>=0)return portraitSpringHeight' in overlay
assert 'miniTransition.start(from,target,velocity,.5f,height->' in overlay and 'layoutPortraitViewport(portraitSpringHeight)' in overlay
assert 'layoutPortraitViewport(resizeHeight)' in overlay and 'portraitTargetHeight(w,h,value)' in overlay
print('PASS inline accessible view-count icon and interruptible actual-height portrait viewport spring')

# X related feed is a dedicated read-only seed-based operation, not a profile or general timeline.
assert 'm==RELATED||m==FOR_YOU' in (Path(__file__).resolve().parents[1]/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge/catalog/CatalogMode.java').read_text()
assert 'x.related(q.subject,q.author,q.cursor)' in catalog
assert 'related?relatedMedia.relatedId()' in x_panel and 'related&&xSource()?relatedMedia.authorId()' in x_panel
assert 'Đăng nhập X trong Cài đặt để xem video liên quan.' in x_panel
assert 'if(key!=null&&!id.equals(key[0]))rows.add(row)' in x_source
assert 'XTimeline.RELATED_FALLBACK' in x_source and 'XTimeline.relatedChunk(html)' in x_source
print('PASS signed-in seed-based X related catalogue and current-post exclusion')

# Creator names are translated as independent cached text, without translating account identity.
title_ref=(java/'TitleRef.java').read_text()
recent=(java/'RecentShelf.java').read_text()
assert 'default String originalAuthor()' in title_ref and 'work.putIfAbsent(id,new TitleRef()' in title_ref
assert '!name.startsWith("@")' in title_ref and 'metadata.startsWith(original+" · ")' in title_ref
assert all('TitleRepository.cardWork(' in source for source in (rows,history,recent,seriesTitles))
assert 'translatedAuthor!=null&&!originalAuthor.equals(translatedAuthor)' in videoRows
assert 'shownTitle(key,author,translated)' in videoRows and 'adapter.updateDetail(list,offset,adapter.detail(offset))' in history
assert 'titles.keySet().retainAll(translationKeys)' in history and 'seriesTitles.detail(e)' in overlay
print('PASS creator-name translation uses shared cache, row toggles, scoped history and every card surface')

# Card overflow: one shared actual menu, no eager social network, identity and account guards.
social_controls=(java/'SocialControls.java').read_text();bili_library=(java/'BiliLibrary.java').read_text();bili_source=(java/'BiliSource.java').read_text()
assert 'PlayerIconButton.MORE,"Tùy chọn video"' in videoRows and 'metaLine.addView(more' in videoRows
assert 'card.more.setOnClickListener(options?' in videoRows and 'card.more.setOnClickListener(null)' in videoRows
assert 'if(longPress&&hasVideoOptions(index))return showVideoOptions(index)' in videoRows
assert 'sameOptionTarget(entry(index),data)&&optionsAllowed(index)' in videoRows and 'allowed.getAsBoolean())menu.actions.get(n).run()' in videoRows
assert 'menu.add("Thêm vào Xem sau",()->SocialControls.quickWatchLater' in videoRows
assert 'menu.add("Thêm vào danh sách đã lưu",()->SocialControls.quickAdd' in videoRows
assert 'menu.add("Lưu vào Đã lưu (Xem sau)",()->SocialControls.quickAdd' in videoRows
assert 'if(item.selected){notice(host,"Video đã có trong danh sách");return;}' in social_controls
assert 'provider.changePost(kind,post,true,folder,expected)' in social_controls
assert 'SocialRepository.begin(key,force)' in social_controls and 'if(!expected.equals(provider.scope()))' in social_controls
assert 'endpoint("/x/v2/history/toview/add")' in bili_library and 'BiliLibrary.watchLaterAdd(bvid,csrf)' in bili_source
assert 'BiliLibrary.LATER));AppEvents.publish(AppEvents.Change.BILI_SAVE)' in (java/'SocialProvider.java').read_text()
assert 'extraOptions(int i,CardActions menu)' in history and 'extraOptions(int i,CardActions menu)' in recent
print('PASS overflow menu, verified account-scoped add-only actions, watch-later request and history options')

# Portrait fullscreen uses the actual retained viewport and one spring for both directions.
assert 'if(fullscreen)return dy>0||portraitFullscreen?9:0;' in (java/'GesturePolicy.java').read_text()
assert 'dragPortraitViewport(portraitStart[0],dy*portraitDragSign[0])' in overlay
assert 'settlePortraitViewport(full,portraitCompact,finger.y*portraitDragSign[0])' in overlay
assert 'int ceiling=fullscreenPanel?Math.max(small,large):h' in overlay
assert 'if(!split&&full!=wasFull){if(full)enterFullscreen(true);else exitFullscreen();}' in overlay
assert 'portrait?dp(48):0' in overlay and 'portrait?2:1' in overlay
assert 'videoTransport.addView(play,1' in overlay and 'progressRow.addView(play,Math.max' in overlay
assert 'boolean expanded=!mini&&!pipChromeHidden();' in overlay
assert 'videoTransport.setVisibility(expanded&&controlsVisible?View.VISIBLE:View.GONE)' in overlay
assert 'fadeUi(videoTransport,visible&&!mini&&!pipChromeHidden(),immediate)' in overlay
assert 'portraitDragSign[0]=GesturePolicy.portraitVideoDragSign(portraitFull,dy)' in overlay
assert 'resizeLogicalHeight,finger.y*portraitDragSign[0],dp(55)' in overlay
assert 'browseResumed&&!mini&&!pipChromeHidden()&&sheetMode==SheetMode.NONE&&adjacentEpisode(1)<0&&!host.hasForwardVideo()' in overlay
assert 'openingLandscapeFullscreen=state.landscape' in overlay
assert 'adjacentEpisode(delta)' in overlay and 'host.openPreviousVideo(this)' in overlay
assert 'nextRelatedUrl()' in x_panel and 'onNavigationChanged(this::syncAdjacentButtons)' in overlay
assert 'previousVideos.size()>64' in main and 'expected.captureMiniPresentation(),true' in main
assert 'forwardVideos.size()>64' in main and 'host.openForwardVideo(this)' in overlay
print('PASS portrait fullscreen viewport gestures, native transport and ordered video navigation')

# Portrait fullscreen content is the same inline layout; no redundant textual content handle.
assert 'if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0,()->openDynamicPage(page));return;}' in overlay
assert 'if(portraitVideoFullscreen()){settlePortraitViewport(false,portraitCompact,0);return;}' in overlay
assert 'if(contentPage==PlayerContentTabs.INFO)return infoContentList;' in overlay
assert 'resizeAtTop=true;resizeX=e.getRawX();resizeY=e.getRawY();resizeStart=renderedPortraitHeight()' in overlay
assert 'setText("Nội dung")' not in (java/'PlayerContentTabs.java').read_text()
print('PASS single portrait content presentation, list-top gesture handoff and label removal')

# Hub data installation uses validated model formats and pinned revisions; no fake engine selection.
hf=(java/'HuggingFaceModels.java').read_text()
hfpolicy=(java/'HuggingFacePolicy.java').read_text()
assert 'HuggingFaceModels.entries(c,true)' in (java/'ModelManager.java').read_text()
assert 'HuggingFaceModels.entries(c,false)' in (java/'ModelManager.java').read_text()
assert 'TelegramMessenger/TinyASR' in hfpolicy and 'DongLao/DongLao-TTS-v1-q8_0-gguf' in hfpolicy
assert 'spec.repo+"/resolve/"+pack.revision+"/"+p.path' in hf
assert 'verifyPart(file,p,job)' in hf and 'StandardCopyOption.ATOMIC_MOVE' in hf
assert 'finally{if(stage.exists())PiperModels.erase(stage);}' in hf
assert 'SpeechRuntimePack.forModel(spec).ready(c)' in hf and 'ready&&selected' in hf
assert 'HuggingFaceModels.owns(item.id)' in hub and 'HuggingFaceModels.catalog(j,repo)' in hub
assert 'hfLookup' in hub and 'hfConfirm' in hub and 'HuggingFaceModels.install(this,pack,j' in hub
assert 'hf-stage-' in (java/'StorageInventory.java').read_text()
hf_options=hub[hub.index('private void hfOptions('):hub.index('private String hfRuntimeMessage(')]
assert 'if(!DongLaoRuntime.ready(this))' in hf_options
assert 'try{io.nmd29.wvttsbridge.playback.PlaybackService.refreshSettings(this);}' in hf_options and 'catch(Exception e)' in hf_options
print('PASS HF model catalogue, fixed adapter allowlist, pinned verified install, cancellation and honest runtime state')

# Optional packages and native adapters use the signed APK's manifests and remain separate.
speech=(java/'SpeechRuntimePack.java').read_text()
assert 'c.getAssets().open(id+"-runtime-sha256.txt")' in speech
assert 'seen.add(name)' in speech and 'verify(stage,parts,job)' in speech
assert 'StandardCopyOption.ATOMIC_MOVE' in speech and 'System.load(file(c,names[0]).getCanonicalPath())' in speech
assert 'new TinyAsrRuntime(c,cfg)' in asr_engine
assert 'if(!config.vad||tiny)VAD.clear()' in (java/'AsrJob.java').read_text()
assert 'DongLaoRuntime.synthesize(app,voice,text)' in (java/'SpeechSynthesis.java').read_text()
assert 'DongLaoRuntime.synthesize(app,voice,text)' in (java/'TtsPreview.java').read_text()
assert 'SpeechRuntimePack.forModel(spec)' in hub and 'pack.install(this,in,j)' in hub
assert 'tools/build-speech-runtimes.sh' in ci and 'assets/$id-runtime-sha256.txt' in ci
assert 'BiliDub-tinyasr-arm64.zip' in ci and 'BiliDub-donglao-arm64.zip' in ci
print('PASS optional TinyASR and DongLao packages, guarded engine selection and independent pipelines')

# Keep passive CC availability out of the video overlay without hiding errors or
# losing the transcript/source-picker state.
overlay=(java/'PlayerOverlay.java').read_text()
status_update=overlay[overlay.index('private void updateStatus('):overlay.index('private String rateText(')]
assert 'subStatus.equals("Không có phụ đề")' in status_update
assert 'subStatus.equals("Chưa xác minh CC")' in status_update
assert 'subStatus.equals("Chưa xác minh CC · ASR chưa bật")' in status_update
assert 'BridgeLog.shortError(error)' in status_update
assert 'text.isEmpty()?View.GONE:View.VISIBLE' in status_update
assert 'String notice=media.subtitleLabel();' in overlay
assert 'originalSubtitleState()==0?"Chưa xác minh CC":"Không có phụ đề"' in overlay
print('PASS player overlay hides passive CC notices, preserves source controls, transcript and playback errors')

# Optional official voice pack shares the signed Build 185 engine. Snapshot each
# selected ID for both synthesis and cache lookup, retaining the default key.
dong=(java/'DongLaoRuntime.java').read_text()
dongpack=(java/'DongLaoVoicePack.java').read_text()
dongdata=(java/'DongLaoVoiceData.java').read_text()
assert 'pack.file(c,"bich-tinh.f32")' in dong and 'DongLaoVoicePack.prompt(c,voice)' in dong
assert 'CueContext.hash("donglao-q8-v1",HuggingFaceModels.revision(c,ENGINE),voice,text)' in dong
assert 'MODEL.get(HuggingFaceModels.revision(app,ENGINE)+":"+voice' in dong
assert 'checkVoice(app,voice)' in dong and 'putString("ttsVoice",id)' in dong
for source in ('SpeechSynthesis.java','TtsPreview.java'):
    src=(java/source).read_text()
    assert 'DongLaoRuntime.key(app,voice,text)' in src and 'DongLaoRuntime.synthesize(app,voice,text)' in src
    assert 'DongLaoRuntime.checkVoice(app,voice)' in src
assert 'DongLaoVoiceData.verifyArchive(stage,catalogue(c))' in dongpack and 'StandardCopyOption.ATOMIC_MOVE' in dongpack
assert 'ARCHIVE_BLOB.equals(HuggingFacePolicy.digest(archive,false))' in dongdata
assert 'new ZipFile(archive)' in dongdata and 'PROMPT_ROWS=62' in dongdata
tts=(java/'TtsChoices.java').read_text()
assert 'dongLaoVoiceList' in tts and 'Lọc giọng' in tts and 'DongLaoVoicePack.installed(a)' in tts
assert 'DongLaoVoicePack.download(this,j' in hub and 'DongLaoVoicePack.remove(this)' in hub
assert 'DongLaoVoicePack.file(c)' in (java/'StorageInventory.java').read_text()
print('PASS DongLao voice selection, scoped cache, reusable runtime and official optional data pack')
