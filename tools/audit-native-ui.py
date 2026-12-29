#!/usr/bin/env python3
"""Guard the Material/AndroidX migration; do not restore alternative UI engines."""
from pathlib import Path
import re
root=Path(__file__).resolve().parents[1]
java=root/'android-tts-bridge/app/src/main/java/io/nmd29/wvttsbridge'
sources={p.stem:p.read_text() for p in java.rglob('*.java')}
legacy={'PlayerDialogs','PlayerSheet','PullRefreshLayout','SwipePager','TabRail','NativeTabs','CollapsingHeaderLayout','BottomTabIcon','TranscriptWordPopup','WordSelection','PageSwipePolicy'}
for name,source in sources.items():
    assert name not in legacy, f'Removed UI engine restored: {name}'
    assert not re.search(r'\b(?:'+ '|'.join(sorted(legacy))+r')\b',source), f'Legacy UI reference: {name}'
    assert not re.search(r'new\s+(?:android\.app\.)?AlertDialog\.Builder\s*\(',source), f'Platform alert builder: {name}'
    assert not re.search(r'\bProgressDialog\b',source), f'Legacy platform progress dialog: {name}'
    assert 'com.google.android.material.R.attr.colorPrimary' not in source, f'colorPrimary belongs to AppCompat resources: {name}'
    assert 'Theme_Material_Dialog_Alert' not in source and 'Theme_Material_Light_Dialog_Alert' not in source, name
    assert not re.search(r'(?s)setGravity\(android\.view\.Gravity\.BOTTOM\).*?setLayout\(android\.view\.ViewGroup\.LayoutParams\.MATCH_PARENT',source), f'Fake bottom sheet: {name}'
required={
 'UiDialogs': ['MaterialAlertDialogBuilder','BottomSheetDialog','RecyclerView','SettingsUi.MenuCard','GridLayoutManager','UiStyle.show(owner,dialog)'],
 'PlayerSheetHost':['CoordinatorLayout','BottomSheetBehavior','STATE_HIDDEN','STATE_COLLAPSED','STATE_EXPANDED','BottomSheetDragHandleView'],
 'PlayerContentTabs':['ViewPager2','TabLayoutMediator','SCROLL_STATE_IDLE'],
 'BrowseHeader':['CoordinatorLayout','AppBarLayout.ScrollingViewBehavior','SCROLL_FLAG_SNAP'],
 'UiStyle':['SwipeRefreshLayout','MaterialColors.getColor','DynamicColors','MaterialButton','Slider'],
 'PlayerOverlay':['setTextIsSelectable(true)','setCustomSelectionActionModeCallback','getSelectionStart()','getSelectionEnd()','UiDialogs.sheet(host,"TTS và âm lượng"'],
 'SubtitleApiDialog':['UiDialogs.sheet(activity,"Nguồn phụ đề"','SettingsUi.menuCard'],
 'PlatformVideoPanel':['UiStyle.pullRefresh','setRefreshing(false)'],
 'WebSourcePanel':['UiStyle.pullRefresh','setRefreshing(false)'],
 'HistoryPanel':['SwipeRefreshLayout','UiStyle.refreshLayout'],
 'ThresholdRefreshLayout':['extends SwipeRefreshLayout','super.dispatchTouchEvent(e)','getProgressViewEndOffset()','getProgressCircleDiameter()'],
 'VideoRows':['SubtitleBadge','new ThumbnailStatus','LinearProgressIndicator','appearanceSample'],
 'MainActivity':['getOnBackPressedDispatcher()'],
 'PlayerIconButton':['extends MaterialButton','R.drawable.glyph_translate'],
 'BrowsePanel':['BottomNavigationView','UiAppearance.navigationIcon(a,index)'],
 'UiAppearance':['R.drawable.browse_explore','R.drawable.browse_following','R.drawable.browse_history','R.drawable.browse_personal'],
 'AppearancePreview':['PlayerIconButton','AppearanceTextButton','PlayerContentTabs','VideoRows.appearanceSample','SettingsUi.symbolRow','BottomNavigationView','UiDialogs.menu','UiDialogs.alert'],
}
for name,markers in required.items():
    for marker in markers:
        assert marker in sources[name], f'Missing official UI wiring: {name}: {marker}'
# Standard sheet, app bar and pager must not reimplement interception/settling.
for name in ('PlayerSheetHost','BrowseHeader'):
    assert not re.search(r'\b(?:onTouchEvent|onInterceptTouchEvent|dispatchTouchEvent|VelocityTracker|ValueAnimator)\b',sources[name]), f'Custom gesture engine: {name}'
assert 'VelocityTracker' not in sources['PlayerContentTabs'] and 'ValueAnimator.of' not in sources['PlayerContentTabs']
assert 'Theme.Material3.DayNight' in (root/'android-tts-bridge/app/src/main/res/values/bili_material.xml').read_text()
print('PASS Material UI baseline, removed engines, native sheet/pager/refresh/selection, exception boundaries')
