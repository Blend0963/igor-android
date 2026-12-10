/*  Igor Connect : remplaçant minimal, au même nom, de model/weather/WeatherMapper de Gadgetbridge (voir
    GADGETBRIDGE.md). Seul getConditionString est gardé, sans Android : un libellé court en français, par groupe de
    codes OpenWeatherMap (Gadgetbridge prend le sien dans ses ressources traduites).
    Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0 (voir LICENSE). */
package nodomain.freeyourgadget.gadgetbridge.model.weather;

public final class WeatherMapper {
    private WeatherMapper() {
    }

    public static String getConditionString(final int code) {
        if (code >= 200 && code < 300) return "Orage";
        if (code >= 300 && code < 400) return "Bruine";
        if (code == 511) return "Pluie verglaçante";
        if (code >= 500 && code < 600) return "Pluie";
        if (code >= 611 && code <= 616) return "Pluie et neige";
        if (code >= 600 && code < 700) return "Neige";
        if (code >= 700 && code < 800) return "Brouillard";
        if (code == 800) return "Ciel dégagé";
        if (code == 801 || code == 802) return "Peu nuageux";
        if (code == 803) return "Nuageux";
        if (code == 804) return "Couvert";
        return "";
    }
}
