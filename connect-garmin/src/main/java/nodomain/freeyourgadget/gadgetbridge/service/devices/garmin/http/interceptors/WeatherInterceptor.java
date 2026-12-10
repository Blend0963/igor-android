/*  Copyright (C) 2024-2026 José Rebelo, Daniele Gobbetti, Sparronator9999, Arjan Schrijver,
                            Thomas Kuehne, Dominic Karvik

    This file is part of Gadgetbridge.

    Gadgetbridge is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    Gadgetbridge is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
// Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect :
// - la météo vient de GarminSupport.getWeatherSpec (celle qu'Igor a donnée) au lieu du singleton Weather ;
// - sans Android : libellés par WeatherMapper (remplaçant en français), jour de la semaine par java.time, pas de
//   lever ni de coucher du soleil (Igor ne les donne pas, et Connect ne connaît pas la position) ;
// - les champs qu'Igor ne donne pas (point de rosée, UV, pression, visibilité, nuages, qualité de l'air) sont absents
//   (null : Gson ne les écrit pas) ; la position demandée par la montre est ignorée ;
// - la réponse JSON n'est pas écrite au journal ; la demande est signalée (onWeatherRequested).
// Les valeurs gardées et leurs conversions (unités, icônes, « fausse » conversion des kelvins) sont celles de
// Gadgetbridge.

package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.interceptors;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import nodomain.freeyourgadget.gadgetbridge.model.WeatherSpec;
import nodomain.freeyourgadget.gadgetbridge.model.weather.WeatherMapper;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.GarminSupport;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpRequest;
import nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.http.GarminHttpResponse;

@SuppressWarnings("unused")
public class WeatherInterceptor implements HttpInterceptor {
    private static final Logger LOG = LoggerFactory.getLogger(WeatherInterceptor.class);

    private static final Gson GSON = new GsonBuilder()
            //.serializeNulls()
            .create();

    private final GarminSupport deviceSupport;

    public WeatherInterceptor(final GarminSupport deviceSupport) {
        this.deviceSupport = deviceSupport;
    }

    @Override
    public boolean supports(@NonNull final GarminHttpRequest request) {
        return ("api.gcs.garmin.com".equals(request.getDomain()) || "api.gcs.garmin.cn".equals(request.getDomain())
                    || "cache.dciwx.com".equals(request.getDomain())) &&
                request.getPath().startsWith("/weather/");
    }

    /// These get requested on connection at most every 5 minutes
    @Override
    @Nullable
    public GarminHttpResponse handle(@NonNull final GarminHttpRequest request) {
        final GarminHttpResponse response = answer(request);
        deviceSupport.onWeatherRequested(response != null);
        return response;
    }

    @Nullable
    private GarminHttpResponse answer(@NonNull final GarminHttpRequest request) {
        final String path = request.getPath();
        final Map<String, String> query = request.getQuery();

        final WeatherSpec weatherSpec = deviceSupport.getWeatherSpec();

        if (weatherSpec == null) {
            LOG.warn("No weather in weather instance");
            return null;
        }

        final Object weatherData;
        switch (path) {
            case "/weather/v1/forecast/day":
            case "/weather/v2/forecast/day":
            {
                final int version = path.startsWith("/weather/v2/") ? 2 : 1;

                final int duration = Math.max(0, Math.min(getQueryInt(query, "duration", 5), 15));
                final String tempUnit = getQueryString(query, "tempUnit", "CELSIUS");

                // Args below only in V2
                final String speedUnit = getQueryString(query, "speedUnit", "KILOMETERS_PER_HOUR");

                final List<WeatherForecastDay> ret = new ArrayList<>(duration);
                ZonedDateTime date = Instant.ofEpochSecond(weatherSpec.getTimestamp()).atZone(ZoneId.systemDefault());
                if (duration > 0) {
                    ret.add(new WeatherForecastDay(version, date, weatherSpec.todayAsDaily(), tempUnit, speedUnit));
                }
                for (int i = 0; i < Math.min(duration, weatherSpec.getForecasts().size() + 1) - 1; i++) {
                    date = date.plusDays(1);
                    ret.add(new WeatherForecastDay(version, date, weatherSpec.getForecasts().get(i), tempUnit, speedUnit));
                }
                weatherData = ret;
                break;
            }
            case "/weather/v1/forecast/hour":
            case "/weather/v2/forecast/hour":
            {
                final int duration = Math.max(0, Math.min(getQueryInt(query, "duration", 13), 48)); // 12 on v
                final String speedUnit = getQueryString(query, "speedUnit", "METERS_PER_SECOND");
                final String tempUnit = getQueryString(query, "tempUnit", "CELSIUS");

                final List<WeatherForecastHour> ret = new ArrayList<>(duration);
                for (int i = 0; i < Math.min(duration, weatherSpec.getHourly().size()); i++) {
                    ret.add(new WeatherForecastHour(
                            Objects.requireNonNull(weatherSpec.getHourly().get(i)),
                            tempUnit,
                            speedUnit
                    ));
                }
                weatherData = ret;
                break;
            }
            case "/weather/v1/current":
            case "/weather/v2/current":
            {
                final String tempUnit = getQueryString(query, "tempUnit", "CELSIUS");
                final String speedUnit = getQueryString(query, "speedUnit", "METERS_PER_SECOND");
                weatherData = new WeatherForecastCurrent(weatherSpec, tempUnit, speedUnit);
                break;
            }
            case "/weather/pointWinds": {
                final float lat = getQueryFloat(query, "lat");
                final float lon = getQueryFloat(query, "lon");
                final String rspFmt = getQueryString(query, "rspFmt", "json");
                if (!"json".equals(rspFmt)) {
                    LOG.error("Unknown response format for pointWinds");
                    return null;
                }
                weatherData = new PointWindsResponse(weatherSpec, lat, lon);
                break;
            }
            default:
                LOG.warn("Unknown weather path");
                return null;
        }

        final String json = GSON.toJson(weatherData);

        final GarminHttpResponse response = new GarminHttpResponse();
        response.setStatus(200);
        response.setBody(json.getBytes(StandardCharsets.UTF_8));
        response.getHeaders().put("Content-Type", "application/json");
        return response;
    }

    private static int getQueryInt(final Map<String, String> query, final String key, final int defaultValue) {
        final String str = query.get(key);
        if (str == null) {
            return defaultValue;
        }
        try {
            return (int) Double.parseDouble(str.trim());
        } catch (final NumberFormatException e) {
            return defaultValue;
        }
    }

    private static float getQueryFloat(final Map<String, String> query, final String key) {
        final String str = query.get(key);
        if (str == null) {
            return 0;
        }
        try {
            return Float.parseFloat(str.trim());
        } catch (final NumberFormatException e) {
            return 0;
        }
    }

    private static String getQueryString(final Map<String, String> query, final String key, final String defaultValue) {
        final String str = query.get(key);
        if (str != null) {
            return str;
        } else {
            return defaultValue;
        }
    }

    public static class WeatherForecastDay {
        public int dayOfWeek; // v2: 1 Monday .. 7 Sunday, v1: 1 Sunday
        public String description;
        public String summary;
        public WeatherValue high;
        public WeatherValue low;
        public Integer precipProb;
        public Integer icon;
        public Integer epochSunrise;
        public Integer epochSunset;
        public Wind wind; // no gusts
        public Integer humidity;

        public WeatherForecastDay(final int version,
                                  final ZonedDateTime date,
                                  final WeatherSpec.Daily dailyForecast,
                                  final String tempUnit,
                                  final String speedUnit) {
            final int isoDay = date.getDayOfWeek().getValue(); // 1 lundi … 7 dimanche
            if (version == 2) {
                // 1 = monday
                dayOfWeek = isoDay;
            } else {
                // 1 = sunday
                dayOfWeek = isoDay % 7 + 1;
            }
            description = WeatherMapper.getConditionString(dailyForecast.getConditionCode());
            summary = WeatherMapper.getConditionString(dailyForecast.getConditionCode());
            high = getTemperature(dailyForecast.getMaxTemp(), tempUnit);
            low = getTemperature(dailyForecast.getMinTemp(), tempUnit);
            precipProb = dailyForecast.getPrecipProbability();
            icon = mapToGarminCondition(dailyForecast.getConditionCode());
            wind = Wind.of(getSpeed(dailyForecast.getWindSpeed(), speedUnit), dailyForecast.getWindDirection());
            humidity = dailyForecast.getHumidity();
        }
    }

    public static class WeatherForecastHour {
        public int epochSeconds;
        public String description;
        public WeatherValue temp;
        public Integer precipProb;
        public Wind wind;
        public Integer icon;
        public Integer relativeHumidity;

        public WeatherForecastHour(final WeatherSpec.Hourly hourlyForecast,
                                   final String tempUnit,
                                   final String speedUnit) {
            epochSeconds = hourlyForecast.getTimestamp();
            description = WeatherMapper.getConditionString(hourlyForecast.getConditionCode());
            temp = getTemperature(hourlyForecast.getTemp(), tempUnit);
            precipProb = hourlyForecast.getPrecipProbability();
            wind = Wind.of(getSpeed(hourlyForecast.getWindSpeed(), speedUnit), hourlyForecast.getWindDirection());
            icon = mapToGarminCondition(hourlyForecast.getConditionCode());
            relativeHumidity = hourlyForecast.getHumidity();
        }
    }

    public static class WeatherForecastCurrent {
        public Integer epochSeconds;
        public WeatherValue temperature;
        public String description;
        public Integer icon;
        public WeatherValue feelsLikeTemperature;
        public Integer relativeHumidity;
        public Wind wind;
        public String locationName;

        public WeatherForecastCurrent(final WeatherSpec weatherSpec, final String tempUnit, final String speedUnit) {
            epochSeconds = weatherSpec.getTimestamp();
            temperature = getTemperature(weatherSpec.getCurrentTemp(), tempUnit);
            description = weatherSpec.getCurrentCondition();
            icon = mapToGarminCondition(weatherSpec.getCurrentConditionCode());
            feelsLikeTemperature = weatherSpec.getFeelsLikeTemp() != null
                    ? getTemperature(weatherSpec.getFeelsLikeTemp(), tempUnit) : null;
            relativeHumidity = weatherSpec.getCurrentHumidity();
            wind = Wind.of(getSpeed(weatherSpec.getWindSpeed(), speedUnit), weatherSpec.getWindDirection());
            locationName = weatherSpec.getLocation();
        }
    }

    public static class WeatherValue {
        public Number value;
        public String units;

        public WeatherValue(final Number value, final String units) {
            this.value = value;
            this.units = units;
        }
    }

    public static class Wind {
        public WeatherValue speed;
        public String directionString;
        public Integer direction;
        //public WeatherValue gustSpeed;

        public Wind(final WeatherValue speed, final Integer direction) {
            this.speed = speed;
            this.directionString = direction != null ? getWindDirection(direction) : null;
            this.direction = direction;
        }

        /** Igor Connect : pas de vent du tout quand ni la vitesse ni la direction ne sont connues. */
        @Nullable
        static Wind of(@Nullable final WeatherValue speed, @Nullable final Integer direction) {
            return speed == null && direction == null ? null : new Wind(speed, direction);
        }
    }

    public static class PointWindsResponse {
        public final CcPointWinds CcPointWinds;

        public PointWindsResponse(final WeatherSpec weatherSpec,
                                  final float lat,
                                  final float lon) {
            CcPointWinds = new CcPointWinds();
            CcPointWinds.i = weatherSpec.getTimestamp();
            CcPointWinds.lat = lat;
            CcPointWinds.lon = lon;
            CcPointWinds.W = new ArrayList<>();
            if (!weatherSpec.getHourly().isEmpty()) {
                final int t0 = weatherSpec.getHourly().get(0).getTimestamp();
                for (int i = 0; i < Math.min(4, weatherSpec.getHourly().size()); i++) {
                    final WeatherSpec.Hourly hourly = Objects.requireNonNull(weatherSpec.getHourly().get(i));
                    final float kmh = hourly.getWindSpeed() != null ? hourly.getWindSpeed() : 0f;
                    final int direction = hourly.getWindDirection() != null ? hourly.getWindDirection() : 0;
                    CcPointWinds.W.add(new PointWind(
                            hourly.getTimestamp() - t0,
                            kmh / 1.852f,
                            direction,
                            (kmh / 1.852f) *  1.47f
                    ));
                }
            }
        }
    }

    public static class CcPointWinds {
        public int i;
        public float lat;
        public float lon;
        public List<PointWind> W;
    }

    public static class PointWind {
        public int t;
        public float s;
        public int d;
        public float g;

        public PointWind(final int timestampOffsetSeconds,
                         final float speedKnots,
                         final int directionDegrees,
                         final float gustsKnots) {
            this.t = timestampOffsetSeconds;
            this.s = speedKnots;
            this.d = directionDegrees;
            this.g = gustsKnots;
        }
    }

    public static String getWindDirection(int degrees) {
        degrees = (degrees % 360 + 360) % 360;

        final String[] directions = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        final int index = (int) Math.round(((double) degrees % 360) / 45);

        return directions[index % 8];
    }

    private static WeatherValue getTemperature(final int kelvin, final String unit) {
        return switch (unit) {
            case "FAHRENHEIT" -> new WeatherValue((kelvin - 273.15) * 9.0 / 5.0 + 32.0, "FAHRENHEIT");
            case "KELVIN" -> new WeatherValue(kelvin, "KELVIN");
            case "CELSIUS" ->
                // #4313 - We do a "wrong" conversion to celsius on purpose
                    new WeatherValue(kelvin - 273, "CELSIUS");
            default -> {
                LOG.warn("Unknown temperature unit, returning CELSIUS");
                // #4313 - We do a "wrong" conversion to celsius on purpose
                yield new WeatherValue(kelvin - 273, "CELSIUS");
            }
        };
    }

    @Nullable
    private static WeatherValue getSpeed(@Nullable final Float kmph, final String unit) {
        if (kmph == null) {
            return null;
        }
        return switch (unit) {
            case "METERS_PER_SECOND" -> new WeatherValue(kmph / 3.6, "METERS_PER_SECOND");
            case "KILOMETERS_PER_HOUR" -> new WeatherValue(kmph, "KILOMETERS_PER_HOUR");
            default -> {
                LOG.warn("Unknown speed unit, returning KILOMETERS_PER_HOUR");
                yield new WeatherValue(kmph, "KILOMETERS_PER_HOUR");
            }
        };
    }

    public static int mapToGarminCondition(final int openWeatherMapCondition) {
        // Icons mapped from a Venu 3:
        // 0 1 2 unk
        // 3 4 5 6 sunny
        // 7 8 9 10 sun cloudy
        // 11 12 cloudy with dashes below
        // 13 14 sun cloud 2 clouds
        // 15 16 clouds
        // 17 rain
        // 18 19 20 21 rain with sun (or night at night?)
        // 22 rain
        // 23 24 unk
        // 25 26 thunder with rain and sun behind
        // 27 thunder with rain
        // 28 29 rain
        // 30 31 32 33 34 snow with clouds
        // 35 36 37 snowflake
        // 38 snow with clouds, with big flake
        // 39 snow with rain
        // 40 41 snow with rain
        // 42 43 44 rain with snow
        // 45 rain with snow
        // 46 wind
        // 47 48 foggy (dashes?)
        // 49 50 51 unk

        //noinspection EnhancedSwitchMigration
        switch (openWeatherMapCondition) {
        //Group 2xx: Thunderstorm
            case 210:  //light thunderstorm::  //11d
            case 200:  //thunderstorm with light rain:  //11d
            case 201:  //thunderstorm with rain:  //11d
            case 202:  //thunderstorm with heavy rain:  //11d
            case 230:  //thunderstorm with light drizzle:  //11d
            case 231:  //thunderstorm with drizzle:  //11d
            case 232:  //thunderstorm with heavy drizzle:  //11d
            case 211:  //thunderstorm:  //11d
            case 212:  //heavy thunderstorm:  //11d
            case 221:  //ragged thunderstorm:  //11d
                return 27;

        //Group 90x: Extreme
            case 901:  //tropical storm
        //Group 7xx: Atmosphere
            case 781:  //tornado:  //[[file:50d.png]]
        //Group 90x: Extreme
            case 900:  //tornado
        // Group 7xx: Atmosphere
            case 771:  //squalls:  //[[file:50d.png]]
        //Group 9xx: Additional
            case 960:  //storm
            case 961:  //violent storm
            case 902:  //hurricane
            case 962:  //hurricane
                return 46;

        //Group 3xx: Drizzle
            case 300:  //light intensity drizzle:  //09d
            case 301:  //drizzle:  //09d
            case 302:  //heavy intensity drizzle:  //09d
            case 310:  //light intensity drizzle rain:  //09d
            case 311:  //drizzle rain:  //09d
            case 312:  //heavy intensity drizzle rain:  //09d
            case 313:  //shower rain and drizzle:  //09d
            case 314:  //heavy shower rain and drizzle:  //09d
            case 321:  //shower drizzle:  //09d
        //Group 5xx: Rain
            case 500:  //light rain:  //10d
            case 501:  //moderate rain:  //10d
            case 502:  //heavy intensity rain:  //10d
            case 503:  //very heavy rain:  //10d
            case 504:  //extreme rain:  //10d
            case 520:  //light intensity shower rain:  //09d
            case 521:  //shower rain:  //09d
            case 522:  //heavy intensity shower rain:  //09d
            case 531:  //ragged shower rain:  //09d
                return 17;

        //Group 90x: Extreme
            case 906:  //hail
            case 615:  //light rain and snow:  //[[file:13d.png]]
            case 616:  //rain and snow:  //[[file:13d.png]]
            case 511:  //freezing rain:  //13d
                return 40;

        //Group 6xx: Snow
            case 611:  //sleet:  //[[file:13d.png]]
            case 612:  //shower sleet:  //[[file:13d.png]]
        //Group 6xx: Snow
            case 600:  //light snow:  //[[file:13d.png]]
            case 601:  //snow:  //[[file:13d.png]]
        //Group 6xx: Snow
            case 602:  //heavy snow:  //[[file:13d.png]]
        //Group 6xx: Snow
            case 620:  //light shower snow:  //[[file:13d.png]]
            case 621:  //shower snow:  //[[file:13d.png]]
            case 622:  //heavy shower snow:  //[[file:13d.png]]
                return 38;


        //Group 7xx: Atmosphere
            case 701:  //mist:  //[[file:50d.png]]
            case 711:  //smoke:  //[[file:50d.png]]
            case 721:  //haze:  //[[file:50d.png]]
            case 731:  //sandcase  dust whirls:  //[[file:50d.png]]
            case 741:  //fog:  //[[file:50d.png]]
            case 751:  //sand:  //[[file:50d.png]]
            case 761:  //dust:  //[[file:50d.png]]
            case 762:  //volcanic ash:  //[[file:50d.png]]
                return 47;

        //Group 800: Clear
            case 800:  //clear sky:  //[[file:01d.png]] [[file:01n.png]]
                return 5;

        //Group 90x: Extreme
            case 904:  //hot
                return 5;

        //Group 80x: Clouds
            case 801:  //few clouds:  //[[file:02d.png]] [[file:02n.png]]
            case 802:  //scattered clouds:  //[[file:03d.png]] [[file:03d.png]]
                return 8;
            case 803:  //broken clouds:  //[[file:04d.png]] [[file:03d.png]]
                return 15;

        //Group 80x: Clouds
            case 804:  //overcast clouds:  //[[file:04d.png]] [[file:04d.png]]
                return 15;

        //Group 9xx: Additional
            case 905:  //windy
            case 951:  //calm
            case 952:  //light breeze
            case 953:  //gentle breeze
            case 954:  //moderate breeze
            case 955:  //fresh breeze
            case 956:  //strong breeze
            case 957:  //high windcase  near gale
            case 958:  //gale
            case 959:  //severe gale
                return 46;

        //Group 90x: Extreme
            case 903:  //cold
            default:
                return 35;
        }
    }
}
