package com.mochi.tube.data;

import com.liskovsoft.googlecommon.common.helpers.RetrofitOkHttpHelper;
import com.liskovsoft.youtubeapi.common.helpers.PostDataHelper;
import com.liskovsoft.youtubeapi.common.models.gen.CommonHelperKt;
import com.liskovsoft.youtubeapi.common.models.impl.NotificationStateImpl;

import okhttp3.OkHttpClient;

/**
 * Puente al motor de SmartTube para pedidos que el motor no trae (chat en vivo, escribir comentarios).
 * Está en Java a propósito: el cliente del motor es «internal» en Kotlin y desde Kotlin no se ve, pero sí desde Java.
 * Si una actualización del motor cambia estos nombres, se arregla solo acá.
 */
public final class Puente {
    private Puente() {}

    /** El cliente HTTP del motor: agrega solo la cuenta vinculada (Authorization) y los encabezados de YouTube. */
    public static OkHttpClient cliente() { return RetrofitOkHttpHelper.getClient(); }

    /** Deja lista la llave de la cuenta (se renueva sola si venció); el motor lo hace antes de cada pedido suyo. */
    public static void prepararCuenta() { com.liskovsoft.youtubeapi.service.YouTubeSignInService.instance().checkAuth(); }

    /** Cuerpo JSON con el contexto del cliente WEB de YouTube más [datos] (un fragmento «"clave":valor»). */
    public static String consultaWeb(String datos) { return PostDataHelper.createQueryWeb(datos); }

    /**
     * Si el canal tiene la campanita en «Ninguna» (el último de los tres estados: Todas, Personalizadas, Ninguna). Se compara lo que
     * mandó YouTube y no isSelected(): el motor le suma una lista propia, que cambia hasta con un «me gusta». Null si no viene el dato.
     */
    public static Boolean campanitaApagada(java.util.List<? extends com.liskovsoft.mediaserviceinterfaces.data.NotificationState> estados) {
        if (estados == null || estados.size() != 3 || !(estados.get(2) instanceof NotificationStateImpl)) return null;
        NotificationStateImpl ninguna = (NotificationStateImpl) estados.get(2);
        Integer elegido = ninguna.getSelectedSateId();
        return elegido == null ? null : elegido.equals(CommonHelperKt.getStateId(ninguna.getNotificationStateItem()));
    }

    public static String consultaTV(String datos) { return PostDataHelper.createQueryTV(datos); }
}
