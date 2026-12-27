import 'dart:async';
import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

/// Single narration session follows the existing player, not the current widget.
typedef DubSample = ({double time, double rate, bool playing, bool ended});

class BiliDubLink {
  BiliDubLink._();
  static final instance = BiliDubLink._();
  static const _channel = MethodChannel('io.nmd29.bilidub/narration-v1');
  final active = ValueNotifier<bool>(false);
  String? _id;
  Timer? _timer;
  DubSample? Function()? _read;
  int _generation = 0;
  bool _busy = false;
  bool _pending = false;
  bool _seeking = false;
  bool _seek = true;

  bool get starting => _pending;

  Future<void> start({
    required Future<Map<String, Object>> Function() load,
    required DubSample? Function() read,
  }) async {
    final stopping = stop();
    final generation = ++_generation;
    _pending = true;
    try {
      await stopping;
      if (generation != _generation) return;
      final track = await load();
      if (generation != _generation || read() == null) return;
      final id = await _channel.invokeMethod<String>('open', {
        'track': jsonEncode(track),
      });
      if (id == null) throw StateError('Không tạo được phiên TTS');
      if (generation != _generation || read() == null) {
        await _channel.invokeMethod<bool>('close', {'id': id});
        return;
      }
      _id = id;
      _read = read;
      _seek = true;
      _seeking = false;
      active.value = true;
      _timer = Timer.periodic(const Duration(milliseconds: 200), (_) {
        unawaited(_tick());
      });
      await _tick();
    } finally {
      if (generation == _generation) _pending = false;
    }
  }

  void beginSeek() {
    if (_id == null) return;
    _seeking = true;
    _seek = true;
    unawaited(_tick());
  }

  void endSeek() {
    if (_id == null) return;
    _seeking = false;
    _seek = true;
    unawaited(_tick());
  }

  Future<void> _tick() async {
    final id = _id;
    if (id == null || _busy) return;
    final generation = _generation;
    _busy = true;
    try {
      final sample = _read?.call();
      if (sample == null) {
        await stop();
        return;
      }
      final seek = _seek;
      _seek = false;
      final accepted = await _channel.invokeMethod<bool>('sync', {
        'id': id,
        'time': sample.time,
        'rate': sample.rate,
        'playing': sample.playing && !_seeking,
        'seek': seek,
        'ended': sample.ended,
      });
      if (accepted != true && generation == _generation) await stop();
    } catch (_) {
      if (generation == _generation) await stop();
    } finally {
      _busy = false;
    }
  }

  Future<void> stop() async {
    ++_generation;
    _timer?.cancel();
    _timer = null;
    final id = _id;
    _id = null;
    _read = null;
    _pending = false;
    active.value = false;
    if (id != null) {
      try {
        await _channel.invokeMethod<bool>('close', {'id': id});
      } catch (_) {
        // The native bridge may already have been destroyed.
      }
    }
  }
}

/// Convert upstream WebVTT timestamps without rounding to whole seconds.
double dubSeconds(String stamp) {
  final parts = stamp.replaceAll(',', '.').split(':');
  if (parts.length < 2 || parts.length > 3) throw FormatException('Timestamp');
  var seconds = 0.0;
  for (final part in parts) {
    final value = double.parse(part);
    if (!value.isFinite || value < 0) throw FormatException('Timestamp');
    seconds = seconds * 60 + value;
  }
  return seconds;
}
