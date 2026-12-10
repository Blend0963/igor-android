/*  Igor Connect : remplaçant minimal, au même nom, de model/WeatherSpec de Gadgetbridge (voir GADGETBRIDGE.md).
    Seuls les champs que lisent WeatherInterceptor et l'encodage FIT (MeteoFit) sont gardés ; ce qu'Igor ne donne pas
    (point de rosée, pression, UV, qualité de l'air, lever du soleil, position) n'y est pas. Les températures sont en
    kelvins entiers (°C arrondi + 273, la conversion « fausse » voulue par Gadgetbridge, #4313), le vent en km/h.
    Un champ null : la valeur est inconnue. Ce fichier fait partie d'Igor Connect, sous licence GNU AGPL-3.0. */
package nodomain.freeyourgadget.gadgetbridge.model;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

public class WeatherSpec {
    /** Secondes Unix. */
    public int timestamp;
    public String location = "";
    public int currentTemp;
    /** Code OpenWeatherMap (Gadgetbridge parle cette langue). */
    public int currentConditionCode = 800;
    public String currentCondition = "";
    @Nullable public Integer currentHumidity;
    public int todayMinTemp;
    public int todayMaxTemp;
    @Nullable public Float windSpeed;
    @Nullable public Integer windDirection;
    @Nullable public Integer precipProbability;
    @Nullable public Integer feelsLikeTemp;
    /** Les jours suivants (aujourd'hui n'y est pas : todayAsDaily). */
    public List<Daily> forecasts = new ArrayList<>();
    public List<Hourly> hourly = new ArrayList<>();

    public int getTimestamp() { return timestamp; }
    public String getLocation() { return location; }
    public int getCurrentTemp() { return currentTemp; }
    public int getCurrentConditionCode() { return currentConditionCode; }
    public String getCurrentCondition() { return currentCondition; }
    @Nullable public Integer getCurrentHumidity() { return currentHumidity; }
    public int getTodayMinTemp() { return todayMinTemp; }
    public int getTodayMaxTemp() { return todayMaxTemp; }
    @Nullable public Float getWindSpeed() { return windSpeed; }
    @Nullable public Integer getWindDirection() { return windDirection; }
    @Nullable public Integer getPrecipProbability() { return precipProbability; }
    @Nullable public Integer getFeelsLikeTemp() { return feelsLikeTemp; }
    public List<Daily> getForecasts() { return forecasts; }
    public List<Hourly> getHourly() { return hourly; }

    /** Aujourd'hui sous la forme d'un jour de prévision (comme WeatherSpec.todayAsDaily de Gadgetbridge). */
    public Daily todayAsDaily() {
        final Daily d = new Daily();
        d.minTemp = todayMinTemp;
        d.maxTemp = todayMaxTemp;
        d.conditionCode = currentConditionCode;
        d.humidity = currentHumidity;
        d.windSpeed = windSpeed;
        d.windDirection = windDirection;
        d.precipProbability = precipProbability;
        return d;
    }

    public static class Daily {
        public int minTemp;
        public int maxTemp;
        public int conditionCode = 800;
        @Nullable public Integer humidity;
        @Nullable public Float windSpeed;
        @Nullable public Integer windDirection;
        @Nullable public Integer precipProbability;

        public int getMinTemp() { return minTemp; }
        public int getMaxTemp() { return maxTemp; }
        public int getConditionCode() { return conditionCode; }
        @Nullable public Integer getHumidity() { return humidity; }
        @Nullable public Float getWindSpeed() { return windSpeed; }
        @Nullable public Integer getWindDirection() { return windDirection; }
        @Nullable public Integer getPrecipProbability() { return precipProbability; }
    }

    public static class Hourly {
        /** Secondes Unix. */
        public int timestamp;
        public int temp;
        public int conditionCode = 800;
        @Nullable public Integer humidity;
        @Nullable public Float windSpeed;
        @Nullable public Integer windDirection;
        @Nullable public Integer precipProbability;

        public int getTimestamp() { return timestamp; }
        public int getTemp() { return temp; }
        public int getConditionCode() { return conditionCode; }
        @Nullable public Integer getHumidity() { return humidity; }
        @Nullable public Float getWindSpeed() { return windSpeed; }
        @Nullable public Integer getWindDirection() { return windDirection; }
        @Nullable public Integer getPrecipProbability() { return precipProbability; }
    }
}
