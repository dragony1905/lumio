package com.dragony.sesyukseltici;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Hızlı ayarlar kutucuğu: uygulamayı açmadan aç/kapat. */
public class BoostTile extends TileService {
    @Override public void onStartListening() { show(BoostService.running); }

    @Override public void onClick() {
        boolean on = !BoostService.running;
        try {
            if (on) BoostService.send(this, BoostService.APPLY);
            else stopService(new Intent(this, BoostService.class));
            show(on);
        } catch (RuntimeException e) {
            // Android arka plandan başlatmaya izin vermezse uygulamayı aç.
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    private void show(boolean on) {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.updateTile();
    }
}
