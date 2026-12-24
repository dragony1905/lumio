package com.cagri.titresim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** Yalnızca "tam" sürümün manifestinde kayıtlıdır. */
public class SmsReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;

        SharedPreferences sp = context.getSharedPreferences(CallReceiver.PREFS, Context.MODE_PRIVATE);
        if (!sp.getBoolean(Messages.KEY_SMS, true)) return;

        SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (parts == null || parts.length == 0 || parts[0] == null) return;

        // Gönderen numara listedeki bir kişiyle eşleşiyor mu? (banka gibi harfli göndericiler eşleşmez)
        String from = parts[0].getOriginatingAddress();
        Messages.fire(context, sp, CallReceiver.find(sp, from));
    }
}
