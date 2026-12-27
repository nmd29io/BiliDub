  /// Prototype: user explicitly starts narration of the current UGC source track.
  Future<void> toggleBiliDubNarration() async {
    final dub = BiliDubLink.instance;
    if (dub.active.value || dub.starting) {
      await dub.stop();
      return;
    }
    if (!Platform.isAndroid || isFileSource || !isUgc) return;
    final controller = plPlayerController;
    final bv = bvid;
    final av = aid;
    final currentCid = cid.value;
    final detail = _videoDetailOrNull();
    final part = detail?.pages?.firstWhereOrNull((p) => p.cid == currentCid);
    final partNumber = part?.page;
    final duration = part?.duration;
    final generation = _subtitleGeneration;

    bool current() => !isClosed &&
        generation == _subtitleGeneration &&
        controller.isCurrentVideoSource(bvid: bv, cid: currentCid);

    DubSample? read() {
      if (!current()) return null;
      final state = controller.videoPlayerController?.state;
      if (state == null || state.duration <= Duration.zero) return null;
      return (
        time: state.position.inMicroseconds / Duration.microsecondsPerSecond,
        rate: state.rate,
        playing: state.playing && !state.buffering && !controller.isSeeking.value,
        ended: state.completed,
      );
    }

    if (partNumber == null || duration == null || duration <= 0 || read() == null) {
      SmartDialog.showToast('BiliDub: chưa xác minh được video');
      return;
    }

    try {
      await dub.start(read: read, load: () async {
        // Reuse the upstream source track and timeline sanitizer, never translated VTT.
        final source = subtitles.asMap().entries.where(
          (e) => !e.value.isAppAiTrack &&
              (e.value.isChineseSourceTrack || e.value.langTag == 'vi') &&
              e.value.subtitleUrlCandidates.isNotEmpty,
        ).toList();
        if (source.isEmpty) throw StateError('No supported source subtitle');
        final selected = source.firstWhere(
          (e) => e.key == vttSubtitlesIndex.value - 1,
          orElse: () => source.first,
        );
        final track = selected.value;
        final cached = _sourceVttSubtitles[selected.key];
        final List<SubtitleCue> cues;
        if (cached != null) {
          cues = SubtitleCues.fromVtt(
            cached.isData ? cached.id : await File(cached.id).readAsString(),
          );
        } else {
          final body = await VideoHttp.fetchSubtitleBodyFor(track);
          if (body == null) throw StateError('No subtitle body');
          cues = SubtitleCues.fromBody(body);
        }
        final observed = controller.videoPlayerController?.state.duration
                .inMicroseconds ?? 0;
        final seconds = observed / Duration.microsecondsPerSecond;
        if (!current() || cues.isEmpty || !SubtitleCues.hasSafePlaybackTimeline(cues)
            || (seconds - duration).abs() > 3) {
          throw StateError('Source identity or timeline mismatch');
        }
        return {
          'language': track.langTag == 'vi' ? 'vi' : 'zh',
          'metadata': {
            'bvid': bv, 'aid': av.toString(), 'cid': currentCid.toString(),
            'part': partNumber, 'duration': seconds, 'expected': duration,
            'title': String.fromCharCodes((detail?.title ?? '').runes.take(120)),
            'track': track.lan, 'method': 'native', 'verification': 'native',
          },
          'cues': [
            for (final cue in cues)
              [dubSeconds(cue.start), dubSeconds(cue.end), cue.text],
          ],
        };
      });
      if (dub.active.value) SmartDialog.showToast('BiliDub · Index / Android TTS');
    } catch (_) {
      SmartDialog.showToast('BiliDub: không mở được phụ đề / TTS');
    }
  }
