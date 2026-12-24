import type { TelemetriaGps } from '../types/api';

export function capturePassiveGps(timeoutMs = 5000): Promise<TelemetriaGps> {
  if (typeof navigator === 'undefined' || !('geolocation' in navigator)) {
    return Promise.resolve({ status: 'INDISPONIVEL' });
  }

  return new Promise((resolve) => {
    let settled = false;
    const safetyTimer = window.setTimeout(() => {
      if (!settled) {
        settled = true;
        resolve({ status: 'INDISPONIVEL' });
      }
    }, timeoutMs + 250);

    try {
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          if (settled) return;
          settled = true;
          window.clearTimeout(safetyTimer);
          const accuracy =
            Number.isFinite(pos.coords.accuracy) && pos.coords.accuracy > 0
              ? pos.coords.accuracy
              : 10;
          resolve({
            status: 'CAPTURADA',
            latitude: pos.coords.latitude,
            longitude: pos.coords.longitude,
            accuracyMeters: accuracy,
          });
        },
        (err) => {
          if (settled) return;
          settled = true;
          window.clearTimeout(safetyTimer);
          if (err.code === err.PERMISSION_DENIED) {
            resolve({ status: 'NEGADA' });
          } else {
            resolve({ status: 'INDISPONIVEL' });
          }
        },
        {
          enableHighAccuracy: true,
          timeout: timeoutMs,
          maximumAge: 60000,
        }
      );
    } catch {
      if (!settled) {
        settled = true;
        window.clearTimeout(safetyTimer);
        resolve({ status: 'INDISPONIVEL' });
      }
    }
  });
}
