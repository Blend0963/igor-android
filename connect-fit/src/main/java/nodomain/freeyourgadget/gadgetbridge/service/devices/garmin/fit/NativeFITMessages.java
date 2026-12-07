/*  Copyright (C) 2026 Freeyourgadget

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
// Repris de Gadgetbridge (commit 87c7c32), modifié pour Igor Connect.

package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit;

import static nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.baseTypes.BaseType.*;
import static nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.fieldDefinitions.FieldDefinitions.*;
import static nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.NativeFITMessage.FieldDefinitionPrimitive;

import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

@SuppressWarnings("DuplicateStringLiteralInspection")
public enum NativeFITMessages {
    DUMMY();
    public static NativeFITMessage FIT_FILE_ID = new NativeFITMessage(0, "FILE_ID", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "type", FILE_TYPE, 1, 0),
            new FieldDefinitionPrimitive(1, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(2, UINT16, "product"),
            new FieldDefinitionPrimitive(3, UINT32Z, "serial_number"),
            new FieldDefinitionPrimitive(4, UINT32, "time_created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT16, "number"),
            new FieldDefinitionPrimitive(6, UINT16, "manufacturer_partner"),
            new FieldDefinitionPrimitive(7, UINT32, "original_time_created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, STRING, "product_name"),
            new FieldDefinitionPrimitive(251, BYTE, "pad")
    ));
    public static NativeFITMessage FIT_CAPABILITIES = new NativeFITMessage(1, "CAPABILITIES", List.of(
            new FieldDefinitionPrimitive(0, UINT8Z, "languages"),
            new FieldDefinitionPrimitive(1, UINT8Z, "sports"),
            new FieldDefinitionPrimitive(21, UINT32Z, "workouts_supported"),
            new FieldDefinitionPrimitive(23, UINT32Z, "connectivity_supported"),
            new FieldDefinitionPrimitive(24, ENUM, "wifi", Bool, 1, 0),
            new FieldDefinitionPrimitive(26, UINT32Z, "audio_prompts")
    ));
    public static NativeFITMessage FIT_DEVICE_SETTINGS() { return new NativeFITMessage(2, "DEVICE_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "active_time_zone"),
            new FieldDefinitionPrimitive(1, UINT32, "utc_offset"),
            new FieldDefinitionPrimitive(2, UINT32, "time_offset", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, ENUM, "summer_time_mode"),
            new FieldDefinitionPrimitive(4, ENUM, "time_mode"),
            new FieldDefinitionPrimitive(5, SINT8, "time_zone_offset", null, 4, 0), // UNIT_HOURS
            new FieldDefinitionPrimitive(8, UINT16, "alarms_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(9, ENUM, "alarms_mode"),
            new FieldDefinitionPrimitive(10, ENUM, "key_tones"),
            new FieldDefinitionPrimitive(11, ENUM, "message_tones"),
            new FieldDefinitionPrimitive(12, ENUM, "backlight_mode"),
            new FieldDefinitionPrimitive(13, UINT8, "backlight_timeout", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(14, UINT8, "backlight", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(15, UINT8, "contrast", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(21, ENUM, "gnss_mode"),
            new FieldDefinitionPrimitive(23, ENUM, "map_orientation"),
            new FieldDefinitionPrimitive(25, ENUM, "map_locations"),
            new FieldDefinitionPrimitive(26, ENUM, "timezone"),
            new FieldDefinitionPrimitive(28, ENUM, "alarms_enabled"),
            new FieldDefinitionPrimitive(30, ENUM, "map_auto_zoom"),
            new FieldDefinitionPrimitive(35, ENUM, "start_of_week"),
            new FieldDefinitionPrimitive(36, ENUM, "activity_tracker_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(38, ENUM, "wifi_auto_upload_enabled"),
            new FieldDefinitionPrimitive(39, UINT32, "clock_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(40, UINT16, "pages_enabled"),
            new FieldDefinitionPrimitive(41, ENUM, "recovery_advice"),
            new FieldDefinitionPrimitive(42, ENUM, "auto_max_hr"),
            new FieldDefinitionPrimitive(45, ENUM, "auto_goal"),
            new FieldDefinitionPrimitive(46, ENUM, "move_alert_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(47, ENUM, "date_mode"),
            new FieldDefinitionPrimitive(48, ENUM, "recording_interval"),
            new FieldDefinitionPrimitive(52, ENUM, "course_navigation"),
            new FieldDefinitionPrimitive(53, ENUM, "off_course_warning"),
            new FieldDefinitionPrimitive(55, ENUM, "display_orientation"),
            new FieldDefinitionPrimitive(56, ENUM, "mounting_side"),
            new FieldDefinitionPrimitive(57, UINT16, "default_page"),
            new FieldDefinitionPrimitive(58, UINT16, "autosync_min_steps", null, 1, 0), // UNIT_STEPS
            new FieldDefinitionPrimitive(59, UINT16, "autosync_min_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(75, ENUM, "course_segments"),
            new FieldDefinitionPrimitive(76, ENUM, "map_show_track"),
            new FieldDefinitionPrimitive(77, ENUM, "map_track_color"),
            new FieldDefinitionPrimitive(80, ENUM, "lactate_threshold_autodetect_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(81, ENUM, "backlight_keys"),
            new FieldDefinitionPrimitive(82, ENUM, "backlight_alerts"),
            new FieldDefinitionPrimitive(83, ENUM, "backlight_gesture"),
            new FieldDefinitionPrimitive(86, ENUM, "ble_auto_upload_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(87, ENUM, "do_not_disturb_sleep"),
            new FieldDefinitionPrimitive(89, ENUM, "auto_sync_frequency"),
            new FieldDefinitionPrimitive(90, UINT32, "auto_activity_detect"),
            new FieldDefinitionPrimitive(92, UINT32Z, "alarms_repeat"),
            new FieldDefinitionPrimitive(94, UINT8, "number_of_screens"),
            new FieldDefinitionPrimitive(95, ENUM, "smart_notification_display_orientation"),
            new FieldDefinitionPrimitive(96, ENUM, "lock_screen"),
            new FieldDefinitionPrimitive(98, ENUM, "wifi_enabled"),
            new FieldDefinitionPrimitive(101, ENUM, "goal_notification"),
            new FieldDefinitionPrimitive(108, ENUM, "detect_max_hr"),
            new FieldDefinitionPrimitive(116, ENUM, "lock_on_road"),
            new FieldDefinitionPrimitive(117, ENUM, "map_show_details"),
            new FieldDefinitionPrimitive(124, UINT8, "current_activity_backlight_brightness", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(125, UINT8, "current_activity_backlight_timeout", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(126, ENUM, "current_activity_backlight_keys"),
            new FieldDefinitionPrimitive(127, ENUM, "current_activity_backlight_alerts"),
            new FieldDefinitionPrimitive(128, ENUM, "current_activity_backlight_gesture"),
            new FieldDefinitionPrimitive(129, ENUM, "marine_chart_mode"),
            new FieldDefinitionPrimitive(132, ENUM, "marine_symbols"),
            new FieldDefinitionPrimitive(133, ENUM, "software_auto_update"),
            new FieldDefinitionPrimitive(134, ENUM, "tap_interface"),
            new FieldDefinitionPrimitive(137, ENUM, "show_segments"),
            new FieldDefinitionPrimitive(138, ENUM, "hourly_alert"),
            new FieldDefinitionPrimitive(139, ENUM, "turn_guidance"),
            new FieldDefinitionPrimitive(141, UINT8, "spo2_mode"),
            new FieldDefinitionPrimitive(142, UINT8, "low_spo2_threshold", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(143, UINT8, "sedentary_hr_threshold", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(144, ENUM, "activity_true_up"),
            new FieldDefinitionPrimitive(148, ENUM, "map_show_contour"),
            new FieldDefinitionPrimitive(151, ENUM, "low_spo2_alert"),
            new FieldDefinitionPrimitive(153, ENUM, "hydration_units"),
            new FieldDefinitionPrimitive(158, ENUM, "hydration_goal"),
            new FieldDefinitionPrimitive(163, ENUM, "hr_low_alert"),
            new FieldDefinitionPrimitive(164, UINT8, "hr_low_alert_limit", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(167, STRING, "map_theme"),
            new FieldDefinitionPrimitive(168, ENUM, "stealth_mode"),
            new FieldDefinitionPrimitive(171, ENUM, "swim_units"),
            new FieldDefinitionPrimitive(174, ENUM, "tap_sensitivity"),
            new FieldDefinitionPrimitive(176, ENUM, "airplane_mode"),
            new FieldDefinitionPrimitive(177, UINT8, "sleep_backlight_brightness", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(178, UINT8, "sleep_backlight_timeout", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(179, ENUM, "sleep_backlight_mode"),
            new FieldDefinitionPrimitive(180, ENUM, "sleep_backlight_alerts"),
            new FieldDefinitionPrimitive(181, ENUM, "sleep_backlight_gesture"),
            new FieldDefinitionPrimitive(186, ENUM, "always_on_display"),
            new FieldDefinitionPrimitive(187, ENUM, "current_activity_always_on_display"),
            new FieldDefinitionPrimitive(188, ENUM, "sleep_always_on_display"),
            new FieldDefinitionPrimitive(189, ENUM, "screen_brightness"),
            new FieldDefinitionPrimitive(190, ENUM, "current_activity_screen_brightness"),
            new FieldDefinitionPrimitive(191, ENUM, "sleep_screen_brightness"),
            new FieldDefinitionPrimitive(192, ENUM, "touch_enabled"),
            new FieldDefinitionPrimitive(193, ENUM, "touch_enabled_activity"),
            new FieldDefinitionPrimitive(194, ENUM, "touch_enabled_sleep"),
            new FieldDefinitionPrimitive(196, UINT8Z, "battery_estimates"),
            new FieldDefinitionPrimitive(198, ENUM, "haptics"),
            new FieldDefinitionPrimitive(215, ENUM, "course_points"),
            new FieldDefinitionPrimitive(216, ENUM, "map_color"),
            new FieldDefinitionPrimitive(217, ENUM, "gnss_default_mode"),
            new FieldDefinitionPrimitive(221, ENUM, "font_mode"),
            new FieldDefinitionPrimitive(231, ENUM, "touch_type_general"),
            new FieldDefinitionPrimitive(232, ENUM, "touch_type_activity"),
            new FieldDefinitionPrimitive(235, ENUM, "map_relief"),
            new FieldDefinitionPrimitive(237, ENUM, "stress_alert"),
            new FieldDefinitionPrimitive(239, ENUM, "rest_notification")
    ));}
    public static NativeFITMessage FIT_USER_PROFILE() { return new NativeFITMessage(3, "USER_PROFILE", List.of(
            new FieldDefinitionPrimitive(0, STRING, "friendly_name"),
            new FieldDefinitionPrimitive(1, ENUM, "gender"),
            new FieldDefinitionPrimitive(2, UINT8, "age", null, 1, 0), // UNIT_YEARS
            new FieldDefinitionPrimitive(3, UINT8, "height", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT16, "weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(5, ENUM, "language", Language, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "elev_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(7, ENUM, "weight_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(8, UINT8, "resting_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(9, UINT8, "default_max_running_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(10, UINT8, "default_max_biking_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(11, UINT8, "default_max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(12, ENUM, "hr_setting"),
            new FieldDefinitionPrimitive(13, ENUM, "speed_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(14, ENUM, "dist_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(16, ENUM, "power_setting"),
            new FieldDefinitionPrimitive(17, ENUM, "activity_class"),
            new FieldDefinitionPrimitive(18, ENUM, "position_setting"),
            new FieldDefinitionPrimitive(21, ENUM, "temperature_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(22, UINT16, "local_id"),
            new FieldDefinitionPrimitive(23, BYTE, "global_id"),
            new FieldDefinitionPrimitive(24, UINT8, "year_of_birth", null, 1, -1900),
            new FieldDefinitionPrimitive(26, ENUM, "pressure_setting"),
            new FieldDefinitionPrimitive(28, UINT32, "wake_time"),
            new FieldDefinitionPrimitive(29, UINT32, "sleep_time"),
            new FieldDefinitionPrimitive(30, ENUM, "height_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(31, UINT16, "user_running_step_length", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(32, UINT16, "user_walking_step_length", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(34, UINT16, "recovery_time"),
            new FieldDefinitionPrimitive(35, UINT32, "recovery_time_start", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(37, UINT16, "lactate_threshold_speed", null, 10, 0), // UNIT_KILOMETER_PER_HOUR
            new FieldDefinitionPrimitive(41, UINT32, "time_last_lthr_running", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(42, UINT32, "time_last_lthr_cycling", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(44, UINT8, "birth_day"),
            new FieldDefinitionPrimitive(45, UINT8Z, "birth_month"),
            new FieldDefinitionPrimitive(47, ENUM, "depth_setting", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(49, UINT32, "dive_count"),
            new FieldDefinitionPrimitive(53, UINT8, "moderate_activity"),
            new FieldDefinitionPrimitive(54, UINT8, "vigorous_activity"),
            new FieldDefinitionPrimitive(58, ENUM, "golf_distance", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(61, ENUM, "wheelchair_mode", Bool, 1, 0),
            new FieldDefinitionPrimitive(62, ENUM, "gender_x"),
            new FieldDefinitionPrimitive(65, ENUM, "running_coach"),
            new FieldDefinitionPrimitive(66, ENUM, "cycling_coach"),
            new FieldDefinitionPrimitive(67, STRING, "user_name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HRM_PROFILE() { return new NativeFITMessage(4, "HRM_PROFILE", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(1, UINT16Z, "hrm_ant_id"),
            new FieldDefinitionPrimitive(2, ENUM, "log_hrv", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, UINT8Z, "hrm_ant_id_trans_type"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SDM_PROFILE() { return new NativeFITMessage(5, "SDM_PROFILE", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(1, UINT16Z, "sdm_ant_id"),
            new FieldDefinitionPrimitive(2, UINT16, "sdm_cal_factor", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, UINT32, "odometer", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, ENUM, "speed_source", Bool, 1, 0),
            new FieldDefinitionPrimitive(5, UINT8Z, "sdm_ant_id_trans_type"),
            new FieldDefinitionPrimitive(7, UINT8, "odometer_rollover"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_BIKE_PROFILE() { return new NativeFITMessage(6, "BIKE_PROFILE", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(3, UINT32, "odometer", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT16Z, "bike_spd_ant_id"),
            new FieldDefinitionPrimitive(5, UINT16Z, "bike_cad_ant_id"),
            new FieldDefinitionPrimitive(6, UINT16Z, "bike_spdcad_ant_id"),
            new FieldDefinitionPrimitive(7, UINT16Z, "bike_power_ant_id"),
            new FieldDefinitionPrimitive(8, UINT16, "custom_wheelsize", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(9, UINT16, "auto_wheelsize", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(10, UINT16, "bike_weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(11, UINT16, "power_cal_factor", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(12, ENUM, "auto_wheel_cal", Bool, 1, 0),
            new FieldDefinitionPrimitive(13, ENUM, "auto_power_zero", Bool, 1, 0),
            new FieldDefinitionPrimitive(14, UINT8, "id"),
            new FieldDefinitionPrimitive(15, ENUM, "spd_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(16, ENUM, "cad_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(17, ENUM, "spdcad_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "power_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(19, UINT8, "crank_length", null, 2, -110), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(20, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(21, UINT8Z, "bike_spd_ant_id_trans_type"),
            new FieldDefinitionPrimitive(22, UINT8Z, "bike_cad_ant_id_trans_type"),
            new FieldDefinitionPrimitive(23, UINT8Z, "bike_spdcad_ant_id_trans_type"),
            new FieldDefinitionPrimitive(24, UINT8Z, "bike_power_ant_id_trans_type"),
            new FieldDefinitionPrimitive(35, UINT8, "color"),
            new FieldDefinitionPrimitive(37, UINT8, "odometer_rollover"),
            new FieldDefinitionPrimitive(38, UINT8Z, "front_gear_num"),
            new FieldDefinitionPrimitive(39, UINT8Z, "front_gear"),
            new FieldDefinitionPrimitive(40, UINT8Z, "rear_gear_num"),
            new FieldDefinitionPrimitive(41, UINT8Z, "rear_gear"),
            new FieldDefinitionPrimitive(44, ENUM, "shimano_di2_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_ZONES_TARGET() { return new NativeFITMessage(7, "ZONES_TARGET", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "max_heart_rate"),
            new FieldDefinitionPrimitive(2, UINT8, "threshold_heart_rate"),
            new FieldDefinitionPrimitive(3, UINT16, "functional_threshold_power"),
            new FieldDefinitionPrimitive(5, ENUM, "hr_calc_type"),
            new FieldDefinitionPrimitive(7, ENUM, "pwr_calc_type"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HR_ZONE() { return new NativeFITMessage(8, "HR_ZONE", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "high_bpm", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(2, STRING, "name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_POWER_ZONE() { return new NativeFITMessage(9, "POWER_ZONE", List.of(
            new FieldDefinitionPrimitive(1, UINT16, "high_value", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(2, STRING, "name"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MET_ZONE() { return new NativeFITMessage(10, "MET_ZONE", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "high_bpm"),
            new FieldDefinitionPrimitive(2, UINT16, "calories", null, 10, 0), // UNIT_KCAL_PER_MINUTE
            new FieldDefinitionPrimitive(3, UINT8, "fat_calories", null, 10, 0), // UNIT_KCAL_PER_MINUTE
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SPORT() { return new NativeFITMessage(12, "SPORT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sport"),
            new FieldDefinitionPrimitive(1, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(3, STRING, "name"),
            new FieldDefinitionPrimitive(5, ENUM, "active", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, UINT8, "color"),
            new FieldDefinitionPrimitive(11, ENUM, "high_contrast", Bool, 1, 0),
            new FieldDefinitionPrimitive(12, UINT8, "activity_profile_index"),
            new FieldDefinitionPrimitive(15, ENUM, "popularity_routing", Bool, 1, 0),
            new FieldDefinitionPrimitive(17, ENUM, "navigation_prompt"),
            new FieldDefinitionPrimitive(18, ENUM, "sharp_bend_warnings", Bool, 1, 0),
            new FieldDefinitionPrimitive(21, ENUM, "workout_videos", Bool, 1, 0),
            new FieldDefinitionPrimitive(22, ENUM, "high_traffic_road_warnings", Bool, 1, 0),
            new FieldDefinitionPrimitive(23, ENUM, "road_hazard_warnings", Bool, 1, 0),
            new FieldDefinitionPrimitive(24, ENUM, "unpaved_road_warnings", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_TRAINING_SETTINGS() { return new NativeFITMessage(13, "TRAINING_SETTINGS", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "virtual_partner", Bool, 1, 0),
            new FieldDefinitionPrimitive(2, UINT16, "virtual_partner_pace", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(3, ENUM, "auto_lap_mode"),
            new FieldDefinitionPrimitive(4, UINT32, "auto_lap_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(5, SINT32, "auto_lap_latitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(6, SINT32, "auto_lap_longitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, ENUM, "auto_pause"),
            new FieldDefinitionPrimitive(8, UINT16, "auto_pause_threshold", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(9, ENUM, "recording_mode"),
            new FieldDefinitionPrimitive(11, UINT8, "data_screens"),
            new FieldDefinitionPrimitive(12, ENUM, "power_averaging", Bool, 1, 0),
            new FieldDefinitionPrimitive(13, ENUM, "cadence_averaging", Bool, 1, 0),
            new FieldDefinitionPrimitive(14, ENUM, "display_pace", Bool, 1, 0),
            new FieldDefinitionPrimitive(15, ENUM, "auto_scroll"),
            new FieldDefinitionPrimitive(18, ENUM, "timer_start_prompt"),
            new FieldDefinitionPrimitive(22, UINT16, "pool_length", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(23, ENUM, "manual_lap"),
            new FieldDefinitionPrimitive(24, ENUM, "extended_power_save_timeout", Bool, 1, 0),
            new FieldDefinitionPrimitive(25, ENUM, "auto_sleep", Bool, 1, 0),
            new FieldDefinitionPrimitive(27, ENUM, "satellites"),
            new FieldDefinitionPrimitive(29, ENUM, "pool_length_unit", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(30, ENUM, "target_mode"),
            new FieldDefinitionPrimitive(31, UINT32, "target_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(32, UINT16, "target_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(33, UINT32, "target_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(35, ENUM, "speed_3_d", Bool, 1, 0),
            new FieldDefinitionPrimitive(36, ENUM, "distance_3_d", Bool, 1, 0),
            new FieldDefinitionPrimitive(37, ENUM, "auto_climb", Bool, 1, 0),
            new FieldDefinitionPrimitive(40, ENUM, "auto_climb_invert_colors", Bool, 1, 0),
            new FieldDefinitionPrimitive(41, SINT32, "auto_climb_vertical_speed", null, 27.778, 0), // UNIT_METER_PER_HOUR
            new FieldDefinitionPrimitive(42, UINT8, "auto_climb_mode_switch", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(46, ENUM, "lap_key", Bool, 1, 0),
            new FieldDefinitionPrimitive(50, ENUM, "workout_target_alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(51, ENUM, "timer_start_auto", Bool, 1, 0),
            new FieldDefinitionPrimitive(52, UINT16, "timer_start_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(53, ENUM, "segment_alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(54, UINT32, "autolap_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(55, ENUM, "proximity_alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(57, ENUM, "countdown_start", Bool, 1, 0),
            new FieldDefinitionPrimitive(60, ENUM, "count_repetitions"),
            new FieldDefinitionPrimitive(63, ENUM, "climb_pro", Bool, 1, 0),
            new FieldDefinitionPrimitive(67, ENUM, "track_consumption", Bool, 1, 0),
            new FieldDefinitionPrimitive(69, UINT16, "bottle_size", null, 1, 0), // UNIT_MILLILITER
            new FieldDefinitionPrimitive(70, ENUM, "volume"),
            new FieldDefinitionPrimitive(76, ENUM, "incident_detection_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(78, ENUM, "climb_pro_detection"),
            new FieldDefinitionPrimitive(79, ENUM, "breathwork_vibration", Bool, 1, 0),
            new FieldDefinitionPrimitive(80, UINT16, "minimum_ride_duration", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(86, UINT8, "lane_number"),
            new FieldDefinitionPrimitive(87, ENUM, "broadcast_heart_rate", Bool, 1, 0),
            new FieldDefinitionPrimitive(93, ENUM, "self_evaluation"),
            new FieldDefinitionPrimitive(95, ENUM, "flashlight"),
            new FieldDefinitionPrimitive(96, ENUM, "flashlight_mode"),
            new FieldDefinitionPrimitive(97, ENUM, "flashlight_speed"),
            new FieldDefinitionPrimitive(98, ENUM, "flashlight_color"),
            new FieldDefinitionPrimitive(102, ENUM, "speed_pro", Bool, 1, 0),
            new FieldDefinitionPrimitive(103, ENUM, "touch"),
            new FieldDefinitionPrimitive(105, ENUM, "autopause"),
            new FieldDefinitionPrimitive(106, ENUM, "record_temperature", Bool, 1, 0),
            new FieldDefinitionPrimitive(107, ENUM, "distance_unit"),
            new FieldDefinitionPrimitive(108, ENUM, "speed_unit"),
            new FieldDefinitionPrimitive(109, ENUM, "running_power_mode"),
            new FieldDefinitionPrimitive(110, ENUM, "account_for_wind", Bool, 1, 0),
            new FieldDefinitionPrimitive(111, ENUM, "climb_pro_mode"),
            new FieldDefinitionPrimitive(117, ENUM, "climb_detection"),
            new FieldDefinitionPrimitive(119, ENUM, "climb_pro_terrain"),
            new FieldDefinitionPrimitive(122, ENUM, "big_numbers_mode", Bool, 1, 0),
            new FieldDefinitionPrimitive(123, UINT32, "target_repetitions"),
            new FieldDefinitionPrimitive(124, ENUM, "ask_pool_size", Bool, 1, 0),
            new FieldDefinitionPrimitive(125, ENUM, "jump_mode"),
            new FieldDefinitionPrimitive(127, ENUM, "detect_track", Bool, 1, 0),
            new FieldDefinitionPrimitive(128, UINT16, "pack_weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(129, ENUM, "pack_mode", Bool, 1, 0),
            new FieldDefinitionPrimitive(130, ENUM, "touch_lock"),
            new FieldDefinitionPrimitive(131, ENUM, "audio_prompt_output"),
            new FieldDefinitionPrimitive(153, UINT32, "precise_target_speed", null, 1000000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_DATA_SCREEN() { return new NativeFITMessage(14, "DATA_SCREEN", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, UINT8, "field_count"),
            new FieldDefinitionPrimitive(4, UINT8, "zone_fields"),
            new FieldDefinitionPrimitive(7, UINT16, "data_fields"),
            new FieldDefinitionPrimitive(8, ENUM, "layout"),
            new FieldDefinitionPrimitive(9, UINT8, "position"),
            new FieldDefinitionPrimitive(10, ENUM, "screen_type"),
            new FieldDefinitionPrimitive(12, ENUM, "hidden", Bool, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_GOAL() { return new NativeFITMessage(15, "GOAL", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "start_date", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "end_date", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, ENUM, "type", Goal, 1, 0),
            new FieldDefinitionPrimitive(5, UINT32, "value"),
            new FieldDefinitionPrimitive(6, ENUM, "repeat", Bool, 1, 0),
            new FieldDefinitionPrimitive(7, UINT32, "target_value"),
            new FieldDefinitionPrimitive(8, ENUM, "recurrence", GoalRecurrence, 1, 0),
            new FieldDefinitionPrimitive(9, UINT16, "recurrence_value"),
            new FieldDefinitionPrimitive(10, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(11, ENUM, "source", GoalSource, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_ALERT() { return new NativeFITMessage(16, "ALERT", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "metric"),
            new FieldDefinitionPrimitive(2, UINT32, "value"),
            new FieldDefinitionPrimitive(3, ENUM, "status"),
            new FieldDefinitionPrimitive(4, STRING, "message"),
            new FieldDefinitionPrimitive(5, ENUM, "repeat", Bool, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_RANGE_ALERT() { return new NativeFITMessage(17, "RANGE_ALERT", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "metric"),
            new FieldDefinitionPrimitive(2, ENUM, "low_status"),
            new FieldDefinitionPrimitive(3, UINT16, "low_value"),
            new FieldDefinitionPrimitive(4, ENUM, "high_status"),
            new FieldDefinitionPrimitive(5, UINT16, "high_value"),
            new FieldDefinitionPrimitive(12, ENUM, "low_alert", Bool, 1, 0),
            new FieldDefinitionPrimitive(13, ENUM, "high_alert", Bool, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SESSION() { return new NativeFITMessage(18, "SESSION", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, ENUM, "sport"),
            new FieldDefinitionPrimitive(6, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(7, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(10, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(11, UINT16, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(13, UINT16, "total_fat_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(14, UINT16, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(15, UINT16, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(16, UINT8, "avg_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(17, UINT8, "max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(18, UINT8, "avg_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(19, UINT8, "max_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(20, UINT16, "avg_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(21, UINT16, "max_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(22, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(23, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(24, UINT8, "total_training_effect", null, 10, 0),
            new FieldDefinitionPrimitive(25, UINT16, "first_lap_index"),
            new FieldDefinitionPrimitive(26, UINT16, "num_laps"),
            new FieldDefinitionPrimitive(27, UINT8, "event_group"),
            new FieldDefinitionPrimitive(28, ENUM, "trigger"),
            new FieldDefinitionPrimitive(29, SINT32, "nec_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(30, SINT32, "nec_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(31, SINT32, "swc_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(32, SINT32, "swc_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(33, UINT16, "num_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(34, UINT16, "normalized_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(35, UINT16, "training_stress_score", null, 10, 0),
            new FieldDefinitionPrimitive(36, UINT16, "intensity_factor", null, 1000, 0),
            new FieldDefinitionPrimitive(37, UINT16, "left_right_balance"),
            new FieldDefinitionPrimitive(38, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(39, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(41, UINT32, "avg_stroke_count", null, 10, 0), // UNIT_STORKES_PER_LAP
            new FieldDefinitionPrimitive(42, UINT16, "avg_stroke_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(43, ENUM, "swim_stroke"),
            new FieldDefinitionPrimitive(44, UINT16, "pool_length", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(45, UINT16, "threshold_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(46, ENUM, "pool_length_unit", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(47, UINT16, "num_active_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(48, UINT32, "total_work", null, 1, 0), // UNIT_JOULE
            new FieldDefinitionPrimitive(49, UINT16, "avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(50, UINT16, "max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(51, UINT8, "gps_accuracy", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(52, SINT16, "avg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(53, SINT16, "avg_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(54, SINT16, "avg_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(55, SINT16, "max_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(56, SINT16, "max_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(57, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(58, SINT8, "max_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(59, UINT32, "total_moving_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(60, SINT16, "avg_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(61, SINT16, "avg_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(62, SINT16, "max_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(63, SINT16, "max_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(64, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(65, UINT32, "time_in_hr_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(66, UINT32, "time_in_speed_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(67, UINT32, "time_in_cadence_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(68, UINT32, "time_in_power_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(69, UINT32, "avg_lap_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(70, UINT16, "best_lap_index"),
            new FieldDefinitionPrimitive(71, UINT16, "min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(78, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(79, UINT16, "avg_strokes_per_length", null, 10, 0), // UNIT_STROKES_PER_LENGTH
            new FieldDefinitionPrimitive(80, UINT16, "avg_swolf"),
            new FieldDefinitionPrimitive(82, UINT16, "player_score"),
            new FieldDefinitionPrimitive(83, UINT16, "opponent_score"),
            new FieldDefinitionPrimitive(84, STRING, "opponent_name"),
            new FieldDefinitionPrimitive(85, UINT16, "stroke_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(86, UINT16, "zone_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(87, UINT16, "max_ball_speed", null, 100, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(88, UINT16, "avg_ball_speed", null, 100, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(89, UINT16, "avg_vertical_oscillation", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(90, UINT16, "avg_stance_time_percent", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(91, UINT16, "avg_stance_time", null, 10, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(92, UINT8, "avg_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(93, UINT8, "max_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(94, UINT8, "total_fractional_cycles", null, 128, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(95, UINT16, "avg_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(96, UINT16, "min_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(97, UINT16, "max_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(98, UINT16, "avg_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(99, UINT16, "min_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(100, UINT16, "max_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(101, UINT8, "avg_left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(102, UINT8, "avg_right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(103, UINT8, "avg_left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(104, UINT8, "avg_right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(105, UINT8, "avg_combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(106, UINT16, "num_segment_laps"),
            new FieldDefinitionPrimitive(107, UINT16, "front_gear_shift_count"),
            new FieldDefinitionPrimitive(108, UINT16, "rear_gear_shift_count"),
            new FieldDefinitionPrimitive(109, UINT8, "sport_profile_index"),
            new FieldDefinitionPrimitive(110, STRING, "sport_profile_name"),
            new FieldDefinitionPrimitive(111, UINT8, "sport_index"),
            new FieldDefinitionPrimitive(112, UINT32, "time_standing", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(113, UINT16, "stand_count"),
            new FieldDefinitionPrimitive(114, SINT8, "avg_left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(115, SINT8, "avg_right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(116, UINT8, "avg_left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(117, UINT8, "avg_left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(118, UINT8, "avg_right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(119, UINT8, "avg_right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(120, UINT16, "avg_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(121, UINT16, "max_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(122, UINT8, "avg_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(123, UINT8, "max_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(124, UINT32, "enhanced_avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(125, UINT32, "enhanced_max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(126, UINT32, "enhanced_avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(127, UINT32, "enhanced_min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(128, UINT32, "enhanced_max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(129, UINT16, "avg_lev_motor_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(130, UINT16, "max_lev_motor_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(131, UINT8, "lev_battery_consumption", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(132, UINT16, "avg_vertical_ratio", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(133, UINT16, "avg_stance_time_balance", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(134, UINT16, "avg_step_length", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(137, UINT8, "total_anaerobic_training_effect", null, 10, 0),
            new FieldDefinitionPrimitive(139, UINT16, "avg_vam", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(140, UINT32, "avg_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(141, UINT32, "max_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(142, UINT32, "surface_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(143, UINT8, "start_cns", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(144, UINT8, "end_cns", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(145, UINT16, "start_n2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(146, UINT16, "end_n2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(147, UINT8, "avg_respiration_rate"),
            new FieldDefinitionPrimitive(148, UINT8, "max_respiration_rate"),
            new FieldDefinitionPrimitive(149, UINT8, "min_respiration_rate"),
            new FieldDefinitionPrimitive(150, SINT8, "min_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(151, UINT16, "total_sets"),
            new FieldDefinitionPrimitive(152, UINT32, "volume", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(155, UINT16, "o2_toxicity", null, 1, 0), // UNIT_OXYGEN_TOXICITY_UNITs
            new FieldDefinitionPrimitive(156, UINT32, "dive_number"),
            new FieldDefinitionPrimitive(157, UINT16, "floors_ascended", null, 1, 0), // UNIT_FLOORS
            new FieldDefinitionPrimitive(158, UINT16, "floors_descended", null, 1, 0), // UNIT_FLOORS
            new FieldDefinitionPrimitive(168, SINT32, "training_load_peak", null, 65536, 0),
            new FieldDefinitionPrimitive(169, UINT16, "enhanced_avg_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(170, UINT16, "enhanced_max_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(177, UINT16, "calories_consumed", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(178, UINT16, "estimated_sweat_loss", null, 1, 0), // UNIT_MILLILITER
            new FieldDefinitionPrimitive(179, UINT16, "fluid_consumed", null, 1, 0), // UNIT_MILLILITER
            new FieldDefinitionPrimitive(180, UINT16, "enhanced_min_respiration_rate", null, 100, 0),
            new FieldDefinitionPrimitive(181, FLOAT32, "total_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(182, FLOAT32, "total_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(183, UINT16, "jump_count"),
            new FieldDefinitionPrimitive(185, UINT8, "execution_score", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(186, FLOAT32, "avg_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(187, FLOAT32, "avg_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(188, ENUM, "primary_benefit"),
            new FieldDefinitionPrimitive(189, UINT16, "start_stress", null, 100, 0),
            new FieldDefinitionPrimitive(190, UINT16, "end_stress", null, 100, 0),
            new FieldDefinitionPrimitive(192, UINT8, "workout_feel"),
            new FieldDefinitionPrimitive(193, UINT8, "workout_rpe"),
            new FieldDefinitionPrimitive(194, UINT8, "avg_spo2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(195, UINT8, "avg_stress", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(196, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(197, UINT8, "sdrr_hrv", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(198, UINT8, "rmssd_hrv", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(199, UINT8, "total_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(200, UINT8, "total_fractional_descent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(201, UINT8, "max_stress"),
            new FieldDefinitionPrimitive(202, UINT8, "recovery_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(203, UINT32, "battery_gain", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(204, UINT16, "solar_intensity", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(205, UINT8, "beginning_potential", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(206, UINT8, "ending_potential", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(207, UINT8, "min_stamina", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(208, UINT16, "avg_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(209, UINT16, "min_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(210, UINT16, "max_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(211, UINT32, "avg_grade_adjusted_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(212, ENUM, "wind_data", Bool, 1, 0),
            new FieldDefinitionPrimitive(215, UINT8, "beginning_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(216, UINT8, "ending_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(219, UINT8, "unpaved_surface", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(220, UINT16, "pack_weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(221, UINT32, "total_equivalent_distance", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(222, UINT16, "step_speed_loss", null, 100, 0), // UNIT_CENTIMETER_PER_SECOND
            new FieldDefinitionPrimitive(223, UINT16, "step_speed_loss_percentage", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(224, SINT32, "avg_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(225, SINT32, "max_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(226, SINT32, "normalized_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_LAP() { return new NativeFITMessage(19, "LAP", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(6, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(10, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(11, UINT16, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(12, UINT16, "total_fat_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(13, UINT16, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(14, UINT16, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(15, UINT8, "avg_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(16, UINT8, "max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(17, UINT8, "avg_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(18, UINT8, "max_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(19, UINT16, "avg_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(20, UINT16, "max_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(21, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(22, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(23, ENUM, "intensity"),
            new FieldDefinitionPrimitive(24, ENUM, "lap_trigger"),
            new FieldDefinitionPrimitive(25, ENUM, "sport"),
            new FieldDefinitionPrimitive(26, UINT8, "event_group"),
            new FieldDefinitionPrimitive(27, SINT32, "nec_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(28, SINT32, "nec_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(29, SINT32, "swc_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(30, SINT32, "swc_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(32, UINT16, "num_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(33, UINT16, "normalized_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(34, UINT16, "left_right_balance"),
            new FieldDefinitionPrimitive(35, UINT16, "first_length_index"),
            new FieldDefinitionPrimitive(37, UINT16, "avg_stroke_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(38, ENUM, "swim_stroke", SwimStroke, 1, 0),
            new FieldDefinitionPrimitive(39, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(40, UINT16, "num_active_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(41, UINT32, "total_work", null, 1, 0), // UNIT_JOULE
            new FieldDefinitionPrimitive(42, UINT16, "avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(43, UINT16, "max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(44, UINT8, "gps_accuracy", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(45, SINT16, "avg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(46, SINT16, "avg_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(47, SINT16, "avg_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(48, SINT16, "max_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(49, SINT16, "max_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(50, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(51, SINT8, "max_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(52, UINT32, "total_moving_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(53, SINT16, "avg_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(54, SINT16, "avg_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(55, SINT16, "max_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(56, SINT16, "max_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(57, UINT32, "time_in_hr_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(58, UINT32, "time_in_speed_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(59, UINT32, "time_in_cadence_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(60, UINT32, "time_in_power_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(61, UINT16, "repetition_num"),
            new FieldDefinitionPrimitive(62, UINT16, "min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(63, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(70, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(71, UINT16, "wkt_step_index"),
            new FieldDefinitionPrimitive(73, UINT16, "avg_swolf"),
            new FieldDefinitionPrimitive(74, UINT16, "opponent_score"),
            new FieldDefinitionPrimitive(75, UINT16, "stroke_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(76, UINT16, "zone_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(77, UINT16, "avg_vertical_oscillation", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(78, UINT16, "avg_stance_time_percent", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(79, UINT16, "avg_stance_time", null, 10, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(80, UINT8, "avg_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(81, UINT8, "max_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(82, UINT8, "total_fractional_cycles", null, 128, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(83, UINT16, "player_score"),
            new FieldDefinitionPrimitive(84, UINT16, "avg_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(85, UINT16, "min_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(86, UINT16, "max_total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(87, UINT16, "avg_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(88, UINT16, "min_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(89, UINT16, "max_saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(90, UINT16, "avg_strokes_per_length", null, 10, 0), // UNIT_STROKES_PER_LENGTH
            new FieldDefinitionPrimitive(91, UINT8, "avg_left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(92, UINT8, "avg_right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(93, UINT8, "avg_left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(94, UINT8, "avg_right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(95, UINT8, "avg_combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(96, UINT16, "front_gear_shift_count"),
            new FieldDefinitionPrimitive(97, UINT16, "rear_gear_shift_count"),
            new FieldDefinitionPrimitive(98, UINT32, "time_standing", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(99, UINT16, "stand_count"),
            new FieldDefinitionPrimitive(100, SINT8, "avg_left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(101, SINT8, "avg_right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(102, UINT8, "avg_left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(103, UINT8, "avg_left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(104, UINT8, "avg_right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(105, UINT8, "avg_right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(106, UINT16, "avg_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(107, UINT16, "max_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(108, UINT8, "avg_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(109, UINT8, "max_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(110, UINT32, "enhanced_avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(111, UINT32, "enhanced_max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(112, UINT32, "enhanced_avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(113, UINT32, "enhanced_min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(114, UINT32, "enhanced_max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(115, UINT16, "avg_lev_motor_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(116, UINT16, "max_lev_motor_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(117, UINT8, "lev_battery_consumption", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(118, UINT16, "avg_vertical_ratio", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(119, UINT16, "avg_stance_time_balance", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(120, UINT16, "avg_step_length", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(121, UINT16, "avg_vam", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(122, UINT32, "avg_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(123, UINT32, "max_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(124, SINT8, "min_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(125, UINT16, "floors_ascended", null, 1, 0), // UNIT_FLOORS
            new FieldDefinitionPrimitive(126, UINT16, "floors_descended", null, 1, 0), // UNIT_FLOORS
            new FieldDefinitionPrimitive(136, UINT16, "enhanced_avg_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(137, UINT16, "enhanced_max_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(145, UINT16, "est_sweat_loss", null, 1, 0), // UNIT_MILLILITER
            new FieldDefinitionPrimitive(147, UINT8, "avg_respiration_rate"),
            new FieldDefinitionPrimitive(148, UINT8, "max_respiration_rate"),
            new FieldDefinitionPrimitive(149, FLOAT32, "total_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(150, FLOAT32, "total_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(151, UINT16, "jump_count"),
            new FieldDefinitionPrimitive(152, UINT8, "execution_score", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(153, FLOAT32, "avg_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(154, FLOAT32, "avg_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(155, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(156, UINT8, "total_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(157, UINT8, "total_fractional_descent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(158, UINT16, "avg_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(159, UINT16, "min_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(160, UINT16, "max_core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(161, UINT32, "avg_grade_adjusted_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(163, UINT8, "unpaved", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(164, UINT16, "step_speed_loss_distance", null, 100, 0), // UNIT_CENTIMETER_PER_SECOND
            new FieldDefinitionPrimitive(165, UINT16, "step_speed_loss_percentage", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(166, SINT32, "avg_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(167, SINT32, "max_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(168, SINT32, "normalized_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_RECORD() { return new NativeFITMessage(20, "RECORD", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(1, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, UINT16, "altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT8, "heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(4, UINT8, "cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(5, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(6, UINT16, "speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(7, UINT16, "power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(8, BYTE, "compressed_speed_distance"),
            new FieldDefinitionPrimitive(9, SINT16, "grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(10, UINT8, "resistance"),
            new FieldDefinitionPrimitive(11, SINT32, "time_from_course", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, UINT8, "cycle_length", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(13, SINT8, "temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(17, UINT8, "speed_1s", null, 16, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(18, UINT8, "cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(19, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(28, UINT16, "compressed_accumulated_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(29, UINT32, "accumulated_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(30, UINT8, "left_right_balance"),
            new FieldDefinitionPrimitive(31, UINT8, "gps_accuracy", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(32, SINT16, "vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(33, UINT16, "calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(39, UINT16, "vertical_oscillation", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(40, UINT16, "stance_time_percent", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(41, UINT16, "stance_time", null, 10, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(42, ENUM, "activity_type"),
            new FieldDefinitionPrimitive(43, UINT8, "left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(44, UINT8, "right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(45, UINT8, "left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(46, UINT8, "right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(47, UINT8, "combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(48, UINT8, "time128", null, 128, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(49, ENUM, "stroke_type"),
            new FieldDefinitionPrimitive(50, UINT8, "zone"),
            new FieldDefinitionPrimitive(51, UINT16, "ball_speed", null, 100, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(52, UINT16, "cadence256", null, 256, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(53, UINT8, "fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(54, UINT16, "total_hemoglobin_conc", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(55, UINT16, "total_hemoglobin_conc_min", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(56, UINT16, "total_hemoglobin_conc_max", null, 100, 0), // UNIT_GRAM_PER_DECILITER
            new FieldDefinitionPrimitive(57, UINT16, "saturated_hemoglobin_percent", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(58, UINT16, "saturated_hemoglobin_percent_min", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(59, UINT16, "saturated_hemoglobin_percent_max", null, 10, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(61, UINT16, "altitude_alt", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(62, UINT8, "device_index"),
            new FieldDefinitionPrimitive(66, SINT16, "reference_pressure", null, 1, -101325), // UNIT_PASCAL
            new FieldDefinitionPrimitive(67, SINT8, "left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(68, SINT8, "right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(69, UINT8, "left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(70, UINT8, "left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(71, UINT8, "right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(72, UINT8, "right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(73, UINT32, "enhanced_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(78, UINT32, "enhanced_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(81, UINT8, "battery_soc", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(82, UINT16, "motor_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(83, UINT16, "vertical_ratio", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(84, UINT16, "stance_time_balance", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(85, UINT16, "step_length", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(87, UINT16, "cycle_length16", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(90, SINT8, "performance_condition"),
            new FieldDefinitionPrimitive(91, UINT32, "absolute_pressure", null, 1, 0), // UNIT_PASCAL
            new FieldDefinitionPrimitive(92, UINT32, "depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(93, UINT32, "next_stop_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(94, UINT32, "next_stop_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(95, UINT32, "time_to_surface", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(96, UINT32, "ndl_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(97, UINT8, "cns_load", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(98, UINT16, "n2_load", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(99, UINT8, "respiration_rate", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(100, SINT32, "position_lat_alt", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(101, SINT32, "position_long_alt", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(107, ENUM, "position_status"),
            new FieldDefinitionPrimitive(108, UINT16, "enhanced_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(114, FLOAT32, "grit"),
            new FieldDefinitionPrimitive(115, FLOAT32, "flow"),
            new FieldDefinitionPrimitive(116, UINT16, "current_stress", null, 100, 0),
            new FieldDefinitionPrimitive(117, UINT16, "ebike_travel_range", null, 1, 0), // UNIT_KILOMETER
            new FieldDefinitionPrimitive(118, UINT8, "ebike_battery_level", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(119, UINT8, "ebike_assist_mode"),
            new FieldDefinitionPrimitive(120, UINT8, "ebike_assist_level_percent", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(121, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(122, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(123, UINT32, "air_time_remaining", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(124, UINT16, "pressure_sac", null, 100, 0), // UNIT_BAR_PER_MINUTE
            new FieldDefinitionPrimitive(125, UINT16, "volume_sac", null, 100, 0), // UNIT_LITER_PER_MINUTE
            new FieldDefinitionPrimitive(126, UINT16, "rmv", null, 100, 0), // UNIT_LITER_PER_MINUTE
            new FieldDefinitionPrimitive(127, SINT32, "ascent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(129, UINT8, "po2", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(133, UINT8, "spo2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(136, UINT8, "wrist_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(137, UINT8, "stamina_potential", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(138, UINT8, "stamina", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(139, UINT16, "core_temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(140, UINT32, "grade_adjusted_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(141, UINT16, "calorie_rate", null, 10, 0), // UNIT_KCAL_PER_MINUTE
            new FieldDefinitionPrimitive(143, UINT8, "body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(144, UINT8, "external_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(146, UINT16, "step_speed_loss_distance", null, 100, 0), // UNIT_CENTIMETER_PER_SECOND
            new FieldDefinitionPrimitive(147, UINT16, "step_speed_loss_percentage", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(148, SINT32, "force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_EVENT() { return new NativeFITMessage(21, "EVENT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(2, UINT16, "data16"),
            new FieldDefinitionPrimitive(3, UINT32, "data"),
            new FieldDefinitionPrimitive(4, UINT8, "event_group"),
            new FieldDefinitionPrimitive(7, UINT16, "score"),
            new FieldDefinitionPrimitive(8, UINT16, "opponent_score"),
            new FieldDefinitionPrimitive(9, UINT8Z, "front_gear_num"),
            new FieldDefinitionPrimitive(10, UINT8Z, "front_gear"),
            new FieldDefinitionPrimitive(11, UINT8Z, "rear_gear_num"),
            new FieldDefinitionPrimitive(12, UINT8Z, "rear_gear"),
            new FieldDefinitionPrimitive(13, UINT8, "device_index"),
            new FieldDefinitionPrimitive(14, ENUM, "activity_type"),
            new FieldDefinitionPrimitive(15, UINT32, "start_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(16, ENUM, "activity_subtype"),
            new FieldDefinitionPrimitive(21, ENUM, "radar_threat_level_max"),
            new FieldDefinitionPrimitive(22, UINT8, "radar_threat_count"),
            new FieldDefinitionPrimitive(23, UINT8, "radar_threat_avg_approach_speed", null, 10, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(24, UINT8, "radar_threat_max_approach_speed", null, 10, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DEVICE_USED() { return new NativeFITMessage(22, "DEVICE_USED", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "speed"),
            new FieldDefinitionPrimitive(1, UINT8, "distance"),
            new FieldDefinitionPrimitive(2, UINT8, "cadence"),
            new FieldDefinitionPrimitive(3, UINT8, "elevation"),
            new FieldDefinitionPrimitive(4, UINT8, "heart_rate"),
            new FieldDefinitionPrimitive(5, ENUM, "calorie"),
            new FieldDefinitionPrimitive(6, UINT8, "power"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DEVICE_INFO() { return new NativeFITMessage(23, "DEVICE_INFO", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "device_index"),
            new FieldDefinitionPrimitive(1, UINT8, "device_type"),
            new FieldDefinitionPrimitive(2, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(3, UINT32Z, "serial_number"),
            new FieldDefinitionPrimitive(4, UINT16, "product"),
            new FieldDefinitionPrimitive(5, UINT16, "software_version", null, 100, 0),
            new FieldDefinitionPrimitive(6, UINT8, "hardware_version"),
            new FieldDefinitionPrimitive(7, UINT32, "cum_operating_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT8, "reception_quality", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(10, UINT16, "battery_voltage", null, 256, 0), // UNIT_VOLT
            new FieldDefinitionPrimitive(11, UINT8, "battery_status", BatteryStatus, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "sensor_position"),
            new FieldDefinitionPrimitive(19, STRING, "descriptor"),
            new FieldDefinitionPrimitive(20, UINT8Z, "ant_transmission_type"),
            new FieldDefinitionPrimitive(21, UINT16Z, "ant_device_number"),
            new FieldDefinitionPrimitive(22, ENUM, "ant_network"),
            new FieldDefinitionPrimitive(24, UINT32Z, "ant_id"),
            new FieldDefinitionPrimitive(25, ENUM, "source_type"),
            new FieldDefinitionPrimitive(27, STRING, "product_name"),
            new FieldDefinitionPrimitive(29, UINT8, "ble_address"),
            new FieldDefinitionPrimitive(32, UINT8, "battery_level", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_WORKOUT() { return new NativeFITMessage(26, "WORKOUT", List.of(
            new FieldDefinitionPrimitive(4, ENUM, "sport"),
            new FieldDefinitionPrimitive(5, UINT32Z, "capabilities"),
            new FieldDefinitionPrimitive(6, UINT16, "num_valid_steps"),
            new FieldDefinitionPrimitive(8, STRING, "wkt_name"),
            new FieldDefinitionPrimitive(9, ENUM, "duration_type", WktStepDuration, 1, 0),
            new FieldDefinitionPrimitive(10, UINT32, "duration_value"),
            new FieldDefinitionPrimitive(11, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(12, UINT16, "num_sessions"),
            new FieldDefinitionPrimitive(13, ENUM, "transitions", Bool, 1, 0),
            new FieldDefinitionPrimitive(14, UINT16, "pool_length", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(15, ENUM, "pool_length_unit", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(17, STRING, "wkt_description"),
            new FieldDefinitionPrimitive(20, UINT16, "workout_index"),
            new FieldDefinitionPrimitive(21, UINT32, "time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(22, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(23, ENUM, "time_flag"),
            new FieldDefinitionPrimitive(24, ENUM, "distance_flag"),
            new FieldDefinitionPrimitive(25, ENUM, "wheelchair", Bool, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_WORKOUT_STEP() { return new NativeFITMessage(27, "WORKOUT_STEP", List.of(
            new FieldDefinitionPrimitive(0, STRING, "wkt_step_name"),
            new FieldDefinitionPrimitive(1, ENUM, "duration_type", WktStepDuration, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "duration_value"),
            new FieldDefinitionPrimitive(3, ENUM, "target_type", WktStepTarget, 1, 0),
            new FieldDefinitionPrimitive(4, UINT32, "target_value"),
            new FieldDefinitionPrimitive(5, UINT32, "custom_target_value_low"),
            new FieldDefinitionPrimitive(6, UINT32, "custom_target_value_high"),
            new FieldDefinitionPrimitive(7, ENUM, "intensity", Intensity, 1, 0),
            new FieldDefinitionPrimitive(8, STRING, "notes"),
            new FieldDefinitionPrimitive(9, ENUM, "equipment", WorkoutEquipment, 1, 0),
            new FieldDefinitionPrimitive(10, UINT16, "exercise_category"),
            new FieldDefinitionPrimitive(11, UINT16, "exercise_name"),
            new FieldDefinitionPrimitive(12, UINT16, "exercise_weight", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(13, UINT16, "weight_display_unit", FitBaseUnit, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "skip_last_recover", Bool, 1, 0),
            new FieldDefinitionPrimitive(19, ENUM, "secondary_target_type", WktStepTarget, 1, 0),
            new FieldDefinitionPrimitive(20, UINT32, "secondary_target_value"),
            new FieldDefinitionPrimitive(21, UINT32, "secondary_custom_target_value_low"),
            new FieldDefinitionPrimitive(22, UINT32, "secondary_custom_target_value_high"),
            new FieldDefinitionPrimitive(26, UINT8, "exercise_weight_percent"),
            new FieldDefinitionPrimitive(27, UINT16, "exercise_weight_type"),
            new FieldDefinitionPrimitive(30, ENUM, "swim_drill_type", WktSwimDrill, 1, 0),
            new FieldDefinitionPrimitive(31, UINT16, "workout_index"),
            new FieldDefinitionPrimitive(35, UINT8, "exercise_load_category", ExerciseLoadCategory, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SCHEDULE() { return new NativeFITMessage(28, "SCHEDULE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(1, UINT16, "product"),
            new FieldDefinitionPrimitive(2, UINT32Z, "serial_number"),
            new FieldDefinitionPrimitive(3, UINT32, "time_created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, ENUM, "completed", Bool, 1, 0),
            new FieldDefinitionPrimitive(5, ENUM, "type"),
            new FieldDefinitionPrimitive(6, UINT32, "scheduled_time")
    ));}
    public static NativeFITMessage FIT_LOCATION() { return new NativeFITMessage(29, "LOCATION", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, UINT16, "symbol", LocationSymbol, 1, 0),
            new FieldDefinitionPrimitive(4, UINT16, "altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(5, UINT16, "enhanced_altitude", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(6, STRING, "description"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_WEIGHT_SCALE() { return new NativeFITMessage(30, "WEIGHT_SCALE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "weight", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(1, UINT16, "percent_fat", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, UINT16, "percent_hydration", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, UINT16, "visceral_fat_mass", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(4, UINT16, "bone_mass", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(5, UINT16, "muscle_mass", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(7, UINT16, "basal_met", null, 4, 0), // UNIT_KCAL_PER_DAY
            new FieldDefinitionPrimitive(8, UINT8, "physique_rating"),
            new FieldDefinitionPrimitive(9, UINT16, "active_met", null, 4, 0), // UNIT_KCAL_PER_DAY
            new FieldDefinitionPrimitive(10, UINT8, "metabolic_age", null, 1, 0), // UNIT_YEARS
            new FieldDefinitionPrimitive(11, UINT8, "visceral_fat_rating"),
            new FieldDefinitionPrimitive(12, UINT16, "user_profile_index"),
            new FieldDefinitionPrimitive(13, UINT16, "bmi", null, 10, 0), // UNIT_KILOGRAM_PER_SQUARE_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_COURSE() { return new NativeFITMessage(31, "COURSE", List.of(
            new FieldDefinitionPrimitive(4, ENUM, "sport"),
            new FieldDefinitionPrimitive(5, STRING, "name"),
            new FieldDefinitionPrimitive(6, UINT32Z, "capabilities"),
            new FieldDefinitionPrimitive(7, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_COURSE_POINT() { return new NativeFITMessage(32, "COURSE_POINT", List.of(
            new FieldDefinitionPrimitive(1, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(5, ENUM, "type", CoursePoint, 1, 0),
            new FieldDefinitionPrimitive(6, STRING, "name"),
            new FieldDefinitionPrimitive(8, ENUM, "favorite", Bool, 1, 0),
            new FieldDefinitionPrimitive(11, STRING, "label"),
            new FieldDefinitionPrimitive(13, UINT32, "cutoff", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(14, STRING, "notes"),
            new FieldDefinitionPrimitive(15, UINT32, "rest_duration", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_TOTALS() { return new NativeFITMessage(33, "TOTALS", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "timer_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "distance", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(2, UINT32, "calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(3, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(4, UINT32, "elapsed_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT16, "sessions"),
            new FieldDefinitionPrimitive(6, UINT32, "active_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT8, "sport_index"),
            new FieldDefinitionPrimitive(10, STRING, "activity_profile"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_ACTIVITY() { return new NativeFITMessage(34, "ACTIVITY", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT16, "num_sessions"),
            new FieldDefinitionPrimitive(2, ENUM, "type"),
            new FieldDefinitionPrimitive(3, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(4, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(5, UINT32, "local_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, UINT8, "event_group"),
            new FieldDefinitionPrimitive(8, STRING, "name"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SOFTWARE() { return new NativeFITMessage(35, "SOFTWARE", List.of(
            new FieldDefinitionPrimitive(3, UINT16, "version", null, 100, 0),
            new FieldDefinitionPrimitive(5, STRING, "part_number"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_FILE_CAPABILITIES() { return new NativeFITMessage(37, "FILE_CAPABILITIES", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "type"),
            new FieldDefinitionPrimitive(1, UINT8Z, "flags"),
            new FieldDefinitionPrimitive(2, STRING, "directory"),
            new FieldDefinitionPrimitive(3, UINT16, "max_count"),
            new FieldDefinitionPrimitive(4, UINT32, "max_size", null, 1, 0), // UNIT_BYTES
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MESG_CAPABILITIES() { return new NativeFITMessage(38, "MESG_CAPABILITIES", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "file"),
            new FieldDefinitionPrimitive(1, UINT16, "mesg_num"),
            new FieldDefinitionPrimitive(2, ENUM, "count_type"),
            new FieldDefinitionPrimitive(3, UINT16, "count"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_FIELD_CAPABILITIES() { return new NativeFITMessage(39, "FIELD_CAPABILITIES", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "file"),
            new FieldDefinitionPrimitive(1, UINT16, "mesg_num"),
            new FieldDefinitionPrimitive(2, UINT8, "field_num"),
            new FieldDefinitionPrimitive(3, UINT16, "count"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_FILE_CREATOR() { return new NativeFITMessage(49, "FILE_CREATOR", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "software_version"),
            new FieldDefinitionPrimitive(1, UINT8, "hardware_version"),
            new FieldDefinitionPrimitive(2, STRING, "name")
    ));}
    public static NativeFITMessage FIT_BLOOD_PRESSURE() { return new NativeFITMessage(51, "BLOOD_PRESSURE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "systolic_pressure", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(1, UINT16, "diastolic_pressure", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(2, UINT16, "mean_arterial_pressure", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(3, UINT16, "map_3_sample_mean", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(4, UINT16, "map_morning_values", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(5, UINT16, "map_evening_values", null, 1, 0), // UNIT_MILLIMETER_OF_MERCURY
            new FieldDefinitionPrimitive(6, UINT8, "heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(7, ENUM, "heart_rate_type"),
            new FieldDefinitionPrimitive(8, ENUM, "status"),
            new FieldDefinitionPrimitive(9, UINT16, "user_profile_index"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SPEED_ZONE() { return new NativeFITMessage(53, "SPEED_ZONE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "high_value", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MONITORING() { return new NativeFITMessage(55, "MONITORING", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "device_index"),
            new FieldDefinitionPrimitive(1, UINT16, "calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(2, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT32, "cycles", null, 2, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(4, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, ENUM, "activity_type"),
            new FieldDefinitionPrimitive(6, ENUM, "activity_subtype"),
            new FieldDefinitionPrimitive(7, ENUM, "activity_level"),
            new FieldDefinitionPrimitive(8, UINT16, "distance_16", null, 1, 0), // UNIT_100 * m
            new FieldDefinitionPrimitive(9, UINT16, "cycles_16", null, 1, 0), // UNIT_2 * cycles (steps)
            new FieldDefinitionPrimitive(10, UINT16, "active_time_16", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(11, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, SINT16, "temperature", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(14, SINT16, "temperature_min", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(15, SINT16, "temperature_max", null, 100, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(16, UINT16, "activity_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(19, UINT16, "active_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(24, BYTE, "current_activity_type_intensity"),
            new FieldDefinitionPrimitive(25, UINT8, "timestamp_min_8", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(26, UINT16, "timestamp_16", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(27, UINT8, "heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(28, UINT8, "intensity", null, 10, 0),
            new FieldDefinitionPrimitive(29, UINT16, "duration_min", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(30, UINT32, "duration", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(31, UINT32, "ascent", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(32, UINT32, "descent", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(33, UINT16, "moderate_activity_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(34, UINT16, "vigorous_activity_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(35, UINT32, "total_ascent", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(36, UINT32, "total_descent", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(37, UINT16, "moderate_activity", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(38, UINT16, "vigorous_activity", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(41, UINT32, "pushes"),
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MAP_LAYER() { return new NativeFITMessage(70, "MAP_LAYER", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "details"),
            new FieldDefinitionPrimitive(2, ENUM, "relief_shading"),
            new FieldDefinitionPrimitive(11, ENUM, "orientation"),
            new FieldDefinitionPrimitive(13, ENUM, "user_locations", Bool, 1, 0),
            new FieldDefinitionPrimitive(14, ENUM, "auto_zoom", Bool, 1, 0),
            new FieldDefinitionPrimitive(15, ENUM, "guide_text"),
            new FieldDefinitionPrimitive(16, ENUM, "track_log", Bool, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "map_track_color"),
            new FieldDefinitionPrimitive(20, ENUM, "courses", Bool, 1, 0),
            new FieldDefinitionPrimitive(22, ENUM, "marine_chart_mode"),
            new FieldDefinitionPrimitive(23, ENUM, "spot_soundings", Bool, 1, 0),
            new FieldDefinitionPrimitive(24, ENUM, "light_sectors"),
            new FieldDefinitionPrimitive(25, ENUM, "marine_symbol_set"),
            new FieldDefinitionPrimitive(27, ENUM, "segments", Bool, 1, 0),
            new FieldDefinitionPrimitive(28, ENUM, "contours", Bool, 1, 0),
            new FieldDefinitionPrimitive(29, STRING, "map_theme"),
            new FieldDefinitionPrimitive(31, ENUM, "popularity", Bool, 1, 0),
            new FieldDefinitionPrimitive(33, ENUM, "map_color"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_ROUTING() { return new NativeFITMessage(71, "ROUTING", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "routing_mode"),
            new FieldDefinitionPrimitive(1, ENUM, "calculation_method"),
            new FieldDefinitionPrimitive(2, ENUM, "lock_on_road", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, UINT16, "avoidances"),
            new FieldDefinitionPrimitive(4, ENUM, "route_recalculation"),
            new FieldDefinitionPrimitive(5, ENUM, "type"),
            new FieldDefinitionPrimitive(7, ENUM, "course_recalculation"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_TRAINING_FILE() { return new NativeFITMessage(72, "TRAINING_FILE", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "type"),
            new FieldDefinitionPrimitive(1, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(2, UINT16, "product"),
            new FieldDefinitionPrimitive(3, UINT32Z, "serial_number"),
            new FieldDefinitionPrimitive(4, UINT32, "time_created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HRV() { return new NativeFITMessage(78, "HRV", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "time", null, 1000, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_USER_METRICS() { return new NativeFITMessage(79, "USER_METRICS", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "vo2_max", null, 292.57142857142856, 0), // UNIT_ML_KG_MIN
            new FieldDefinitionPrimitive(1, UINT8, "age", null, 1, 0), // UNIT_YEARS
            new FieldDefinitionPrimitive(2, UINT8, "height", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT16, "weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(4, ENUM, "gender"),
            new FieldDefinitionPrimitive(5, ENUM, "activity_score", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(6, UINT8, "max_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(8, UINT16, "remaining_recovery_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(9, UINT16, "monthly_load"),
            new FieldDefinitionPrimitive(10, UINT8, "minimal_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(11, UINT16, "lactate_threshold_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(12, UINT16, "lactate_threshold_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(13, UINT16, "lactate_threshold_speed", null, 10, 0), // UNIT_KILOMETER_PER_HOUR
            new FieldDefinitionPrimitive(15, UINT8, "beginning_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(16, UINT32, "start_of_activity", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(19, SINT32, "first_vo2_max", null, 18724.571428571428, 0), // UNIT_ML_KG_MIN
            new FieldDefinitionPrimitive(23, SINT16, "time_zone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(25, UINT32, "wake_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(26, UINT32, "sleep_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(29, UINT32, "running_max_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(30, UINT32, "cycling_max_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(31, UINT8, "stamina_potential_load", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(32, UINT8, "stamina_potential_distance", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(33, UINT16, "recovery_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(35, UINT32, "end_of_previous_activity", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(38, UINT16, "sleep_need", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(39, UINT32, "wake_up_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(40, ENUM, "wheelchair", Bool, 1, 0),
            new FieldDefinitionPrimitive(44, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_ANT_RX() { return new NativeFITMessage(80, "ANT_RX", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "fractional_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, BYTE, "mesg_id"),
            new FieldDefinitionPrimitive(2, BYTE, "mesg_data"),
            new FieldDefinitionPrimitive(3, UINT8, "channel_number"),
            new FieldDefinitionPrimitive(4, BYTE, "data"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ANT_TX() { return new NativeFITMessage(81, "ANT_TX", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "fractional_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, BYTE, "mesg_id"),
            new FieldDefinitionPrimitive(2, BYTE, "mesg_data"),
            new FieldDefinitionPrimitive(3, UINT8, "channel_number"),
            new FieldDefinitionPrimitive(4, BYTE, "data"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ANT_CHANNEL_ID() { return new NativeFITMessage(82, "ANT_CHANNEL_ID", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "channel_number"),
            new FieldDefinitionPrimitive(1, UINT8Z, "device_type"),
            new FieldDefinitionPrimitive(2, UINT16Z, "device_number"),
            new FieldDefinitionPrimitive(3, UINT8Z, "transmission_type"),
            new FieldDefinitionPrimitive(4, UINT8, "device_index")
    ));}
    public static NativeFITMessage FIT_OPEN_WATER_EVENT() { return new NativeFITMessage(89, "OPEN_WATER_EVENT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event_type"),
            new FieldDefinitionPrimitive(1, UINT16, "fractional_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT32, "swim_stroke"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_LENGTH() { return new NativeFITMessage(101, "LENGTH", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT16, "total_strokes", null, 1, 0), // UNIT_STROKES
            new FieldDefinitionPrimitive(6, UINT16, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(7, ENUM, "swim_stroke"),
            new FieldDefinitionPrimitive(9, UINT8, "avg_swimming_cadence", null, 1, 0), // UNIT_STROKES_PER_MINUTE
            new FieldDefinitionPrimitive(10, UINT8, "event_group"),
            new FieldDefinitionPrimitive(11, UINT16, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(12, ENUM, "length_type"),
            new FieldDefinitionPrimitive(18, UINT16, "player_score"),
            new FieldDefinitionPrimitive(19, UINT16, "opponent_score"),
            new FieldDefinitionPrimitive(20, UINT16, "stroke_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(21, UINT16, "zone_count", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(22, UINT16, "enhanced_avg_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(23, UINT16, "enhanced_max_respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(24, UINT8, "avg_respiration_rate"),
            new FieldDefinitionPrimitive(25, UINT8, "max_respiration_rate"),
            new FieldDefinitionPrimitive(26, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MONITORING_INFO() { return new NativeFITMessage(103, "MONITORING_INFO", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, ENUM, "activity_type"),
            new FieldDefinitionPrimitive(3, UINT16, "cycles_to_distance", null, 5000, 0), // UNIT_METER_PER_CYCLE
            new FieldDefinitionPrimitive(4, UINT16, "cycles_to_calories", null, 5000, 0), // UNIT_KCAL_PER_CYCLE
            new FieldDefinitionPrimitive(5, UINT16, "resting_metabolic_rate", null, 1, 0), // UNIT_KCAL_PER_DAY
            new FieldDefinitionPrimitive(7, UINT32, "cycles_goal", null, 2, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_BATTERY() { return new NativeFITMessage(104, "BATTERY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "battery_voltage", null, 1000, 0), // UNIT_VOLT
            new FieldDefinitionPrimitive(1, SINT16, "current", null, 1000, 0), // UNIT_AMPERE
            new FieldDefinitionPrimitive(2, UINT8, "capacity", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, SINT8, "temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_PAD() { return new NativeFITMessage(105, "PAD", List.of(
    ));}
    public static NativeFITMessage FIT_SLAVE_DEVICE() { return new NativeFITMessage(106, "SLAVE_DEVICE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(1, UINT16, "product")
    ));}
    public static NativeFITMessage FIT_BEST_EFFORT() { return new NativeFITMessage(113, "BEST_EFFORT", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT32, "time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, ENUM, "personal_record", Bool, 1, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_PERSONAL_RECORD() { return new NativeFITMessage(114, "PERSONAL_RECORD", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "metric"),
            new FieldDefinitionPrimitive(1, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(5, UINT32, "record"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_CONNECTIVITY() { return new NativeFITMessage(127, "CONNECTIVITY", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "bluetooth_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "bluetooth_le_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "ant_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, STRING, "name"),
            new FieldDefinitionPrimitive(4, ENUM, "live_tracking_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(5, ENUM, "weather_conditions_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "weather_alerts_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(7, ENUM, "auto_activity_upload_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "course_download_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(9, ENUM, "workout_download_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, ENUM, "gps_ephemeris_download_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(11, ENUM, "incident_detection_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(12, ENUM, "grouptrack_enabled", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_WEATHER_CONDITIONS() { return new NativeFITMessage(128, "WEATHER_CONDITIONS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "weather_report", WeatherReport, 1, 0),
            new FieldDefinitionPrimitive(1, SINT8, "temperature", TEMPERATURE, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(2, ENUM, "condition", WeatherStatus, 1, 0),
            new FieldDefinitionPrimitive(3, UINT16, "wind_direction", null, 1, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(4, UINT16, "wind_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(5, UINT8, "precipitation_probability"),
            new FieldDefinitionPrimitive(6, SINT8, "temperature_feels_like", TEMPERATURE, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(7, UINT8, "relative_humidity"),
            new FieldDefinitionPrimitive(8, STRING, "location"),
            new FieldDefinitionPrimitive(9, UINT32, "observed_at_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(10, SINT32, "observed_location_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(11, SINT32, "observed_location_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(12, ENUM, "day_of_week", DayOfWeek, 1, 0),
            new FieldDefinitionPrimitive(13, SINT8, "high_temperature", TEMPERATURE, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(14, SINT8, "low_temperature", TEMPERATURE, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(15, SINT8, "dew_point", TEMPERATURE, 1, 0),
            new FieldDefinitionPrimitive(16, FLOAT32, "uv_index"),
            new FieldDefinitionPrimitive(17, ENUM, "air_quality", WeatherAqi, 1, 0),
            new FieldDefinitionPrimitive(18, UINT32, "atmospheric_pressure", null, 1, 0), // UNIT_PASCAL
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_WEATHER_ALERT() { return new NativeFITMessage(129, "WEATHER_ALERT", List.of(
            new FieldDefinitionPrimitive(0, STRING, "report_id"),
            new FieldDefinitionPrimitive(1, UINT32, "issue_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "expire_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, ENUM, "severity"),
            new FieldDefinitionPrimitive(4, ENUM, "type"),
            new FieldDefinitionPrimitive(5, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(6, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_CADENCE_ZONE() { return new NativeFITMessage(131, "CADENCE_ZONE", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "high_value", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HR() { return new NativeFITMessage(132, "HR", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "fractional_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT8, "time256", null, 256, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, UINT8, "filtered_bpm", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(9, UINT32, "event_timestamp", null, 1024, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(10, BYTE, "event_timestamp_12"),
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_FILES() { return new NativeFITMessage(138, "FILES", List.of(
            new FieldDefinitionPrimitive(1, STRING, "directory"),
            new FieldDefinitionPrimitive(2, STRING, "file"),
            new FieldDefinitionPrimitive(3, UINT8Z, "flags"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_PHYSIOLOGICAL_METRICS() { return new NativeFITMessage(140, "PHYSIOLOGICAL_METRICS", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "avg_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(1, UINT8, "new_hr_max", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(4, UINT8, "aerobic_effect", null, 10, 0),
            new FieldDefinitionPrimitive(5, SINT32, "energy_expenditure", null, 65536, 0), // UNIT_KCAL_PER_MINUTE
            new FieldDefinitionPrimitive(6, SINT32, "total_energy_expenditure", null, 65536, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(7, SINT32, "met_max", null, 18724.571428571428, 0), // UNIT_ML_KG_MIN
            new FieldDefinitionPrimitive(8, SINT8, "met_max_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(9, UINT16, "recovery_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(11, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(12, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(13, UINT8, "minimal_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(14, UINT16, "lactate_threshold_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(15, UINT16, "lactate_threshold_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(16, UINT16, "lactate_threshold_speed", null, 10, 0), // UNIT_KILOMETER_PER_HOUR
            new FieldDefinitionPrimitive(17, SINT8, "ending_performance_condition"),
            new FieldDefinitionPrimitive(20, UINT8, "anaerobic_effect", null, 10, 0),
            new FieldDefinitionPrimitive(21, SINT32, "respiratory_rate", null, 65536, 0),
            new FieldDefinitionPrimitive(25, UINT8, "ending_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(29, SINT32, "first_vo2_max", null, 18724.571428571428, 0), // UNIT_ML_KG_MIN
            new FieldDefinitionPrimitive(30, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(31, SINT8, "avg_humidity"),
            new FieldDefinitionPrimitive(32, SINT32, "avg_altitude", null, 65536, 0), // UNIT_METER
            new FieldDefinitionPrimitive(35, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(36, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(41, ENUM, "primary_benefit"),
            new FieldDefinitionPrimitive(48, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(49, UINT8, "ending_load_stamina", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(50, UINT8, "ending_distance_stamina", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(53, UINT8, "hr_max", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(57, UINT16, "ascent_slow_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(58, UINT16, "ascent_fast_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(60, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(61, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(62, UINT16, "average_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(63, UINT8, "average_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(64, UINT8, "user_weight", null, 1, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(69, UINT16, "time_5k", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(70, UINT16, "time_10k", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(71, UINT16, "time_half_marathon", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(72, UINT16, "time_full_marathon", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_EPO_STATUS() { return new NativeFITMessage(141, "EPO_STATUS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "status"),
            new FieldDefinitionPrimitive(1, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, SINT32, "hint_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, SINT32, "hint_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SEGMENT_LAP() { return new NativeFITMessage(142, "SEGMENT_LAP", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "event", Event, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "event_type", EventType, 1, 0),
            new FieldDefinitionPrimitive(2, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(6, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(10, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(11, UINT16, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(12, UINT16, "total_fat_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(13, UINT16, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(14, UINT16, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(15, UINT8, "avg_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(16, UINT8, "max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(17, UINT8, "avg_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(18, UINT8, "max_cadence", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(19, UINT16, "avg_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(20, UINT16, "max_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(21, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(22, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(23, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(24, UINT8, "event_group"),
            new FieldDefinitionPrimitive(25, SINT32, "nec_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(26, SINT32, "nec_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(27, SINT32, "swc_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(28, SINT32, "swc_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(29, STRING, "name"),
            new FieldDefinitionPrimitive(30, UINT16, "normalized_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(31, UINT16, "left_right_balance"),
            new FieldDefinitionPrimitive(32, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(33, UINT32, "total_work", null, 1, 0), // UNIT_JOULE
            new FieldDefinitionPrimitive(34, UINT16, "avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(35, UINT16, "max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(36, UINT8, "gps_accuracy", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(37, SINT16, "avg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(38, SINT16, "avg_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(39, SINT16, "avg_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(40, SINT16, "max_pos_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(41, SINT16, "max_neg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(42, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(43, SINT8, "max_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(44, UINT32, "total_moving_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(45, SINT16, "avg_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(46, SINT16, "avg_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(47, SINT16, "max_pos_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(48, SINT16, "max_neg_vertical_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(49, UINT32, "time_in_hr_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(50, UINT32, "time_in_speed_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(51, UINT32, "time_in_cadence_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(52, UINT32, "time_in_power_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(53, UINT16, "repetition_num"),
            new FieldDefinitionPrimitive(54, UINT16, "min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(55, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(56, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(57, UINT16, "wkt_step_index"),
            new FieldDefinitionPrimitive(58, ENUM, "sport_event"),
            new FieldDefinitionPrimitive(59, UINT8, "avg_left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(60, UINT8, "avg_right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(61, UINT8, "avg_left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(62, UINT8, "avg_right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(63, UINT8, "avg_combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(64, ENUM, "status"),
            new FieldDefinitionPrimitive(65, STRING, 33, "uuid", null, 1, 0),
            new FieldDefinitionPrimitive(66, UINT8, "avg_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(67, UINT8, "max_fractional_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(68, UINT8, "total_fractional_cycles", null, 128, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(69, UINT16, "front_gear_shift_count"),
            new FieldDefinitionPrimitive(70, UINT16, "rear_gear_shift_count"),
            new FieldDefinitionPrimitive(71, UINT32, "time_standing", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(72, UINT16, "stand_count"),
            new FieldDefinitionPrimitive(73, SINT8, "avg_left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(74, SINT8, "avg_right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(75, UINT8, "avg_left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(76, UINT8, "avg_left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(77, UINT8, "avg_right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(78, UINT8, "avg_right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(79, UINT16, "avg_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(80, UINT16, "max_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(81, UINT8, "avg_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(82, UINT8, "max_cadence_position", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(83, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(84, FLOAT32, "total_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(85, FLOAT32, "total_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(86, FLOAT32, "avg_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(87, FLOAT32, "avg_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(88, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(89, UINT8, "total_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(90, UINT8, "total_fractional_descent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(91, UINT32, "enhanced_avg_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(92, UINT32, "enhanced_max_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(93, UINT32, "enhanced_min_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MULTISPORT_SETTINGS() { return new NativeFITMessage(143, "MULTISPORT_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, ENUM, "transitions", Bool, 1, 0),
            new FieldDefinitionPrimitive(2, UINT8, "number_of_activities"),
            new FieldDefinitionPrimitive(3, ENUM, "auto_pause", Bool, 1, 0),
            new FieldDefinitionPrimitive(4, ENUM, "alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(5, ENUM, "auto_lap", Bool, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "power_save_timeout", Bool, 1, 0),
            new FieldDefinitionPrimitive(7, ENUM, "auto_scroll", Bool, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "repeat", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, ENUM, "sport_change", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_MULTISPORT_ACTIVITY() { return new NativeFITMessage(144, "MULTISPORT_ACTIVITY", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "lock_device"),
            new FieldDefinitionPrimitive(3, STRING, "name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MEMO_GLOB() { return new NativeFITMessage(145, "MEMO_GLOB", List.of(
            new FieldDefinitionPrimitive(0, BYTE, "memo"),
            new FieldDefinitionPrimitive(1, UINT16, "mesg_num"),
            new FieldDefinitionPrimitive(2, UINT16, "parent_index"),
            new FieldDefinitionPrimitive(3, UINT8, "field_num"),
            new FieldDefinitionPrimitive(4, UINT8Z, "data"),
            new FieldDefinitionPrimitive(250, UINT32, "part_index")
    ));}
    public static NativeFITMessage FIT_SENSOR_SETTINGS() { return new NativeFITMessage(147, "SENSOR_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, UINT32Z, "ant_id"),
            new FieldDefinitionPrimitive(2, STRING, "name"),
            new FieldDefinitionPrimitive(3, ENUM, "status"),
            new FieldDefinitionPrimitive(6, ENUM, "wheel_calibration"),
            new FieldDefinitionPrimitive(7, ENUM, "power_calibration"),
            new FieldDefinitionPrimitive(9, UINT8, "crank_length", null, 2, -110), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(10, UINT16, "wheel_size_manual", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(11, UINT16, "calibration_factor", null, 10, 0),
            new FieldDefinitionPrimitive(17, UINT8Z, "gears_front_count"),
            new FieldDefinitionPrimitive(18, UINT8Z, "gears_front"),
            new FieldDefinitionPrimitive(19, UINT8Z, "gears_rear_count"),
            new FieldDefinitionPrimitive(20, UINT8Z, "gears_rear"),
            new FieldDefinitionPrimitive(21, UINT16, "wheel_size_auto", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(25, UINT16, "gear_ratio", null, 100, 0),
            new FieldDefinitionPrimitive(26, UINT16, "bike_weight", null, 10, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(32, UINT16, "product"),
            new FieldDefinitionPrimitive(33, UINT16, "manufacturer"),
            new FieldDefinitionPrimitive(34, UINT16, "firmware_version"),
            new FieldDefinitionPrimitive(41, UINT8, "cycling_beam_focus"),
            new FieldDefinitionPrimitive(43, ENUM, "cycling_dynamics"),
            new FieldDefinitionPrimitive(45, ENUM, "use_for_speed"),
            new FieldDefinitionPrimitive(46, ENUM, "use_for_distance"),
            new FieldDefinitionPrimitive(49, UINT8, "cycling_beam_intensity"),
            new FieldDefinitionPrimitive(50, UINT8, "bluetooth_address"),
            new FieldDefinitionPrimitive(51, ENUM, "connection_type"),
            new FieldDefinitionPrimitive(52, ENUM, "sensor_type"),
            new FieldDefinitionPrimitive(55, UINT16, "chain_weight", null, 1, 0), // UNIT_GRAMM
            new FieldDefinitionPrimitive(56, UINT16, "chain_length", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(57, UINT16, "span_length", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(58, ENUM, "sensor_location"),
            new FieldDefinitionPrimitive(74, ENUM, "pressure_units"),
            new FieldDefinitionPrimitive(75, UINT16, "pressure_rated"),
            new FieldDefinitionPrimitive(76, UINT16, "pressure_reserve"),
            new FieldDefinitionPrimitive(77, UINT16, "pressure_volume"),
            new FieldDefinitionPrimitive(78, ENUM, "used_for_diving"),
            new FieldDefinitionPrimitive(90, UINT8Z, "subwave"),
            new FieldDefinitionPrimitive(91, STRING, "product_name"),
            new FieldDefinitionPrimitive(93, UINT8, "uuid"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SEGMENT_ID() { return new NativeFITMessage(148, "SEGMENT_ID", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, STRING, 33, "uuid", null, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(4, UINT32, "user_profile_primary_key"),
            new FieldDefinitionPrimitive(5, UINT32, "device_id"),
            new FieldDefinitionPrimitive(6, UINT8, "default_race_leader"),
            new FieldDefinitionPrimitive(7, ENUM, "delete_status"),
            new FieldDefinitionPrimitive(8, ENUM, "selection_type")
    ));}
    public static NativeFITMessage FIT_SEGMENT_LEADERBOARD_ENTRY() { return new NativeFITMessage(149, "SEGMENT_LEADERBOARD_ENTRY", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, ENUM, "type"),
            new FieldDefinitionPrimitive(2, UINT32, "group_primary_key"),
            new FieldDefinitionPrimitive(3, UINT32, "activity_id"),
            new FieldDefinitionPrimitive(4, UINT32, "segment_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, STRING, "activity_id_string"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SEGMENT_POINT() { return new NativeFITMessage(150, "SEGMENT_POINT", List.of(
            new FieldDefinitionPrimitive(1, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT16, "altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(5, UINT32, "leader_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, UINT32, "enhanced_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SEGMENT_FILE() { return new NativeFITMessage(151, "SEGMENT_FILE", List.of(
            new FieldDefinitionPrimitive(1, STRING, "file_uuid"),
            new FieldDefinitionPrimitive(3, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(4, UINT32, "user_profile_primary_key"),
            new FieldDefinitionPrimitive(7, ENUM, "leader_type"),
            new FieldDefinitionPrimitive(8, UINT32, "leader_group_primary_key"),
            new FieldDefinitionPrimitive(9, UINT32, "leader_activity_id"),
            new FieldDefinitionPrimitive(10, STRING, "leader_activity_id_string"),
            new FieldDefinitionPrimitive(11, UINT8, "default_race_leader"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_METRONOME() { return new NativeFITMessage(152, "METRONOME", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(1, UINT8, "beats_per_minute", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(2, UINT8, "alert_frequency"),
            new FieldDefinitionPrimitive(3, ENUM, "sound_and_vibe"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_WORKOUT_SESSION() { return new NativeFITMessage(158, "WORKOUT_SESSION", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sport"),
            new FieldDefinitionPrimitive(1, ENUM, "sub_sport"),
            new FieldDefinitionPrimitive(2, UINT16, "num_valid_steps"),
            new FieldDefinitionPrimitive(3, UINT16, "first_step_index"),
            new FieldDefinitionPrimitive(4, UINT16, "pool_length", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(5, ENUM, "pool_length_unit", DisplayMeasure, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_WATCHFACE_SETTINGS() { return new NativeFITMessage(159, "WATCHFACE_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "mode"),
            new FieldDefinitionPrimitive(1, BYTE, "layout"),
            new FieldDefinitionPrimitive(5, UINT8, "accent_color_8"),
            new FieldDefinitionPrimitive(7, BYTE, "background"),
            new FieldDefinitionPrimitive(13, UINT16, "accent_color_16"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_GPS_METADATA() { return new NativeFITMessage(160, "GPS_METADATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, UINT32, "enhanced_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT32, "enhanced_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(5, UINT16, "heading", null, 100, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(6, UINT32, "utc_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(7, SINT16, "velocity", null, 100, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(8, UINT16, "epv"),
            new FieldDefinitionPrimitive(9, UINT16, "eph"),
            new FieldDefinitionPrimitive(10, UINT16, "epe"),
            new FieldDefinitionPrimitive(11, UINT16, "vdop"),
            new FieldDefinitionPrimitive(12, UINT16, "hdop"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_CAMERA_EVENT() { return new NativeFITMessage(161, "CAMERA_EVENT", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, ENUM, "camera_event_type"),
            new FieldDefinitionPrimitive(2, STRING, "camera_file_uuid"),
            new FieldDefinitionPrimitive(3, ENUM, "camera_orientation"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TIMESTAMP_CORRELATION() { return new NativeFITMessage(162, "TIMESTAMP_CORRELATION", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "fractional_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "system_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT16, "fractional_system_timestamp", null, 32768, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "local_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(5, UINT16, "system_timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_GYROSCOPE_DATA() { return new NativeFITMessage(164, "GYROSCOPE_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sample_time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, UINT16, "gyro_x", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(3, UINT16, "gyro_y", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(4, UINT16, "gyro_z", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(5, FLOAT32, "calibrated_gyro_x", null, 1, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(6, FLOAT32, "calibrated_gyro_y", null, 1, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(7, FLOAT32, "calibrated_gyro_z", null, 1, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ACCELEROMETER_DATA() { return new NativeFITMessage(165, "ACCELEROMETER_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sample_time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, UINT16, "accel_x", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(3, UINT16, "accel_y", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(4, UINT16, "accel_z", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(5, FLOAT32, "calibrated_accel_x", null, 1, 0), // UNIT_STANDARD_GRAVITY
            new FieldDefinitionPrimitive(6, FLOAT32, "calibrated_accel_y", null, 1, 0), // UNIT_STANDARD_GRAVITY
            new FieldDefinitionPrimitive(7, FLOAT32, "calibrated_accel_z", null, 1, 0), // UNIT_STANDARD_GRAVITY
            new FieldDefinitionPrimitive(8, SINT16, "compressed_calibrated_accel_x", null, 1, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(9, SINT16, "compressed_calibrated_accel_y", null, 1, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(10, SINT16, "compressed_calibrated_accel_z", null, 1, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_THREE_D_SENSOR_CALIBRATION() { return new NativeFITMessage(167, "THREE_D_SENSOR_CALIBRATION", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sensor_type"),
            new FieldDefinitionPrimitive(1, UINT32, "calibration_factor"),
            new FieldDefinitionPrimitive(2, UINT32, "calibration_divisor", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(3, UINT32, "level_shift"),
            new FieldDefinitionPrimitive(4, SINT32, "offset_cal"),
            new FieldDefinitionPrimitive(5, SINT32, "orientation_matrix", null, 65535, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_VIDEO_FRAME() { return new NativeFITMessage(169, "VIDEO_FRAME", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT32, "frame_number"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_CONNECT_IQ_FIELD() { return new NativeFITMessage(170, "CONNECT_IQ_FIELD", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "app_id"),
            new FieldDefinitionPrimitive(2, UINT32, "data_field"),
            new FieldDefinitionPrimitive(100, UINT8, "screen_id"),
            new FieldDefinitionPrimitive(101, BYTE, "field_bits")
    ));}
    public static NativeFITMessage FIT_CLUBS() { return new NativeFITMessage(173, "CLUBS", List.of(
            new FieldDefinitionPrimitive(2, ENUM, "club_type"),
            new FieldDefinitionPrimitive(3, STRING, "club_nickname"),
            new FieldDefinitionPrimitive(4, ENUM, "flex"),
            new FieldDefinitionPrimitive(6, UINT32, "average_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(8, UINT16, "loft", null, 100, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(9, UINT16, "lie", null, 100, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(19, UINT32, "max_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_OBDII_DATA() { return new NativeFITMessage(174, "OBDII_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, BYTE, "pid"),
            new FieldDefinitionPrimitive(3, BYTE, "raw_data"),
            new FieldDefinitionPrimitive(4, UINT8, "pid_data_size"),
            new FieldDefinitionPrimitive(5, UINT32, "system_time"),
            new FieldDefinitionPrimitive(6, UINT32, "start_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(7, UINT16, "start_timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_NMEA_SENTENCE() { return new NativeFITMessage(177, "NMEA_SENTENCE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, STRING, "sentence"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_AVIATION_ATTITUDE() { return new NativeFITMessage(178, "AVIATION_ATTITUDE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT32, "system_time", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, SINT16, "pitch", null, 10430.38, 0), // UNIT_RADIANS
            new FieldDefinitionPrimitive(3, SINT16, "roll", null, 10430.38, 0), // UNIT_RADIANS
            new FieldDefinitionPrimitive(4, SINT16, "accel_lateral", null, 100, 0), // UNIT_METER_PER_SQUARE_SECOND
            new FieldDefinitionPrimitive(5, SINT16, "accel_normal", null, 100, 0), // UNIT_METER_PER_SQUARE_SECOND
            new FieldDefinitionPrimitive(6, SINT16, "turn_rate", null, 1024, 0), // UNIT_RADIANS_PER_SECOND
            new FieldDefinitionPrimitive(7, ENUM, "stage"),
            new FieldDefinitionPrimitive(8, UINT8, "attitude_stage_complete", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(9, UINT16, "track", null, 10430.38, 0), // UNIT_RADIANS
            new FieldDefinitionPrimitive(10, UINT16, "validity"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_VIDEO() { return new NativeFITMessage(184, "VIDEO", List.of(
            new FieldDefinitionPrimitive(0, STRING, "url"),
            new FieldDefinitionPrimitive(1, STRING, "hosting_provider"),
            new FieldDefinitionPrimitive(2, UINT32, "duration", null, 1, 0) // UNIT_MILLISECONDS
    ));}
    public static NativeFITMessage FIT_VIDEO_TITLE() { return new NativeFITMessage(185, "VIDEO_TITLE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "message_count"),
            new FieldDefinitionPrimitive(1, STRING, "text"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_VIDEO_DESCRIPTION() { return new NativeFITMessage(186, "VIDEO_DESCRIPTION", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "message_count"),
            new FieldDefinitionPrimitive(1, STRING, "text"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_VIDEO_CLIP() { return new NativeFITMessage(187, "VIDEO_CLIP", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "clip_number"),
            new FieldDefinitionPrimitive(1, UINT32, "start_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT16, "start_timestamp_ms"),
            new FieldDefinitionPrimitive(3, UINT32, "end_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT16, "end_timestamp_ms"),
            new FieldDefinitionPrimitive(6, UINT32, "clip_start", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(7, UINT32, "clip_end", null, 1, 0) // UNIT_MILLISECONDS
    ));}
    public static NativeFITMessage FIT_OHR_SETTINGS() { return new NativeFITMessage(188, "OHR_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "enabled"),
            new FieldDefinitionPrimitive(1, UINT16, "sampling_rate", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, ENUM, "transmit_hr", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "transmit_hr_activity"),
            new FieldDefinitionPrimitive(4, ENUM, "swimming"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_WAYPOINT_HANDLING() { return new NativeFITMessage(189, "WAYPOINT_HANDLING", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "action")
    ));}
    public static NativeFITMessage FIT_GOLF_COURSE() { return new NativeFITMessage(190, "GOLF_COURSE", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "course_id"),
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(2, UINT32, "local_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT32, "end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT8, "out"),
            new FieldDefinitionPrimitive(9, UINT8, "in"),
            new FieldDefinitionPrimitive(10, UINT8, "total"),
            new FieldDefinitionPrimitive(11, STRING, "tee"),
            new FieldDefinitionPrimitive(12, UINT8, "slope"),
            new FieldDefinitionPrimitive(21, FLOAT32, "rating"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_GOLF_STATS() { return new NativeFITMessage(191, "GOLF_STATS", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(2, UINT8, "out"),
            new FieldDefinitionPrimitive(3, UINT8, "in"),
            new FieldDefinitionPrimitive(4, UINT16, "total"),
            new FieldDefinitionPrimitive(7, UINT8, "fairway_hit"),
            new FieldDefinitionPrimitive(8, UINT8, "gir"),
            new FieldDefinitionPrimitive(9, UINT8, "putts"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SCORE() { return new NativeFITMessage(192, "SCORE", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "hole_number"),
            new FieldDefinitionPrimitive(2, SINT8, "score"),
            new FieldDefinitionPrimitive(5, SINT8, "putts"),
            new FieldDefinitionPrimitive(6, ENUM, "fairway"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HOLE() { return new NativeFITMessage(193, "HOLE", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "hole_number"),
            new FieldDefinitionPrimitive(1, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(2, UINT8, "par"),
            new FieldDefinitionPrimitive(3, UINT8, "handicap"),
            new FieldDefinitionPrimitive(4, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SHOT() { return new NativeFITMessage(194, "SHOT", List.of(
            new FieldDefinitionPrimitive(1, UINT8, "hole_number"),
            new FieldDefinitionPrimitive(2, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(5, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, UINT32, "club_type"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_INCIDENT_DETECTION() { return new NativeFITMessage(195, "INCIDENT_DETECTION", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "latitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(1, SINT32, "longitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_TRUE_UP() { return new NativeFITMessage(198, "TRUE_UP", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "snapshot_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT16, "calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(2, UINT32, "distance", null, 1, 0), // UNIT_CENTIMETER
            new FieldDefinitionPrimitive(3, UINT32, "steps", null, 1, 0), // UNIT_STEPS
            new FieldDefinitionPrimitive(4, UINT16, "active_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(5, UINT16, "unk_5"),
            new FieldDefinitionPrimitive(6, UINT32, "ascent", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(7, UINT32, "descent", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(8, UINT16, "unk_8"),
            new FieldDefinitionPrimitive(9, UINT16, "unk_9"),
            new FieldDefinitionPrimitive(10, UINT16, "resting_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(11, UINT32, "snapshot_local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, UINT16, "unk_12"),
            new FieldDefinitionPrimitive(13, UINT16, "unk_13"),
            new FieldDefinitionPrimitive(14, UINT32, "resting_heart_rate_today_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(15, UINT8, "resting_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(16, UINT8, "resting_heart_rate_today", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(17, ENUM, "daily_steps_goal_achieved", Bool, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "daily_floors_goal_achieved", Bool, 1, 0),
            new FieldDefinitionPrimitive(19, UINT16, "daily_steps_goal_streak", null, 1, 0), // UNIT_DAYS
            new FieldDefinitionPrimitive(20, UINT16, "daily_floors_goal_streak", null, 1, 0), // UNIT_DAYS
            new FieldDefinitionPrimitive(22, UINT8, "body_battery_gain"),
            new FieldDefinitionPrimitive(23, UINT8, "body_battery_loss"),
            new FieldDefinitionPrimitive(24, UINT8, "body_battery_max"),
            new FieldDefinitionPrimitive(25, UINT8, "body_battery_initial"),
            new FieldDefinitionPrimitive(26, UINT32, "unk_26"),
            new FieldDefinitionPrimitive(29, UINT32, "unk_29"),
            new FieldDefinitionPrimitive(32, SINT16, "stress"),
            new FieldDefinitionPrimitive(33, UINT32, "stress_resting", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(34, UINT32, "stress_low", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(35, UINT32, "stress_medium", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(36, UINT32, "stress_high", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(37, ENUM, "unk_37"),
            new FieldDefinitionPrimitive(38, UINT16, "unk_38"),
            new FieldDefinitionPrimitive(39, UINT16, "unk_39"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_EXD_SCREEN_CONFIGURATION() { return new NativeFITMessage(200, "EXD_SCREEN_CONFIGURATION", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "screen_index"),
            new FieldDefinitionPrimitive(1, UINT8, "field_count"),
            new FieldDefinitionPrimitive(2, ENUM, "layout"),
            new FieldDefinitionPrimitive(3, ENUM, "screen_enabled", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_EXD_DATA_FIELD_CONFIGURATION() { return new NativeFITMessage(201, "EXD_DATA_FIELD_CONFIGURATION", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "screen_index"),
            new FieldDefinitionPrimitive(1, BYTE, "concept_field"),
            new FieldDefinitionPrimitive(2, UINT8, "field_id"),
            new FieldDefinitionPrimitive(3, UINT8, "concept_count"),
            new FieldDefinitionPrimitive(4, ENUM, "display_type"),
            new FieldDefinitionPrimitive(5, STRING, "title")
    ));}
    public static NativeFITMessage FIT_EXD_DATA_CONCEPT_CONFIGURATION() { return new NativeFITMessage(202, "EXD_DATA_CONCEPT_CONFIGURATION", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "screen_index"),
            new FieldDefinitionPrimitive(1, BYTE, "concept_field"),
            new FieldDefinitionPrimitive(2, UINT8, "field_id"),
            new FieldDefinitionPrimitive(3, UINT8, "concept_index"),
            new FieldDefinitionPrimitive(4, UINT8, "data_page"),
            new FieldDefinitionPrimitive(5, UINT8, "concept_key"),
            new FieldDefinitionPrimitive(6, UINT8, "scaling"),
            new FieldDefinitionPrimitive(8, ENUM, "data_units"),
            new FieldDefinitionPrimitive(9, ENUM, "qualifier"),
            new FieldDefinitionPrimitive(10, ENUM, "descriptor"),
            new FieldDefinitionPrimitive(11, ENUM, "is_signed", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_BIKE_RADAR_PROFILE() { return new NativeFITMessage(203, "BIKE_RADAR_PROFILE", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "vehicles_display"),
            new FieldDefinitionPrimitive(1, ENUM, "halo_display"),
            new FieldDefinitionPrimitive(2, ENUM, "tone")
    ));}
    public static NativeFITMessage FIT_FIELD_DESCRIPTION = new NativeFITMessage(206, "FIELD_DESCRIPTION", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "developer_data_index"),
            new FieldDefinitionPrimitive(1, UINT8, "field_definition_number"),
            new FieldDefinitionPrimitive(2, UINT8, "fit_base_type_id"),
            new FieldDefinitionPrimitive(3, STRING, "field_name"),
            new FieldDefinitionPrimitive(4, UINT8, "array"),
            new FieldDefinitionPrimitive(5, STRING, "components"),
            new FieldDefinitionPrimitive(6, UINT8, "scale"),
            new FieldDefinitionPrimitive(7, SINT8, "offset"),
            new FieldDefinitionPrimitive(8, STRING, "units"),
            new FieldDefinitionPrimitive(9, STRING, "bits"),
            new FieldDefinitionPrimitive(10, STRING, "accumulate"),
            new FieldDefinitionPrimitive(13, UINT16, "fit_base_unit_id"),
            new FieldDefinitionPrimitive(14, UINT16, "native_mesg_num"),
            new FieldDefinitionPrimitive(15, UINT8, "native_field_num")
    ));
    public static NativeFITMessage FIT_DEVELOPER_DATA_ID() { return new NativeFITMessage(207, "DEVELOPER_DATA_ID", List.of(
            new FieldDefinitionPrimitive(0, BYTE, "developer_id"),
            new FieldDefinitionPrimitive(1, BYTE, "application_id"),
            new FieldDefinitionPrimitive(2, UINT16, "manufacturer_id"),
            new FieldDefinitionPrimitive(3, UINT8, "developer_data_index"),
            new FieldDefinitionPrimitive(4, UINT32, "application_version")
    ));}
    public static NativeFITMessage FIT_MAGNETOMETER_DATA() { return new NativeFITMessage(208, "MAGNETOMETER_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sample_time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, UINT16, "mag_x", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(3, UINT16, "mag_y", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(4, UINT16, "mag_z", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(5, FLOAT32, "calibrated_mag_x", null, 1, 0), // UNIT_GAUSS
            new FieldDefinitionPrimitive(6, FLOAT32, "calibrated_mag_y", null, 1, 0), // UNIT_GAUSS
            new FieldDefinitionPrimitive(7, FLOAT32, "calibrated_mag_z", null, 1, 0), // UNIT_GAUSS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_BAROMETER_DATA() { return new NativeFITMessage(209, "BAROMETER_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sample_time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, UINT32, "baro_pres", null, 1, 0), // UNIT_PASCAL
            new FieldDefinitionPrimitive(3, UINT32, "enhanced_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ONE_D_SENSOR_CALIBRATION() { return new NativeFITMessage(210, "ONE_D_SENSOR_CALIBRATION", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sensor_type"),
            new FieldDefinitionPrimitive(1, UINT32, "calibration_factor"),
            new FieldDefinitionPrimitive(2, UINT32, "calibration_divisor", null, 1, 0), // UNIT_COUNT
            new FieldDefinitionPrimitive(3, UINT32, "level_shift"),
            new FieldDefinitionPrimitive(4, SINT32, "offset_cal"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MONITORING_HR_DATA() { return new NativeFITMessage(211, "MONITORING_HR_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "resting_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(1, UINT8, "current_day_resting_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TIME_IN_ZONE() { return new NativeFITMessage(216, "TIME_IN_ZONE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "reference_mesg"),
            new FieldDefinitionPrimitive(1, UINT16, "reference_index"),
            new FieldDefinitionPrimitive(2, UINT32, "time_in_hr_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "time_in_speed_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT32, "time_in_cadence_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT32, "time_in_power_zone", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, UINT8, "hr_zone_high_boundary", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(7, UINT16, "speed_zone_high_boundary", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(8, UINT8, "cadence_zone_high_boundary", null, 1, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(9, UINT16, "power_zone_high_boundary", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(10, ENUM, "hr_calc_type"),
            new FieldDefinitionPrimitive(11, UINT8, "max_heart_rate"),
            new FieldDefinitionPrimitive(12, UINT8, "resting_heart_rate"),
            new FieldDefinitionPrimitive(13, UINT8, "threshold_heart_rate"),
            new FieldDefinitionPrimitive(14, ENUM, "pwr_calc_type"),
            new FieldDefinitionPrimitive(15, UINT16, "functional_threshold_power"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SETTINGS_CHANGELOG() { return new NativeFITMessage(217, "SETTINGS_CHANGELOG", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "message_number"),
            new FieldDefinitionPrimitive(1, UINT16, "message_idx"),
            new FieldDefinitionPrimitive(2, UINT8, "field_number"),
            new FieldDefinitionPrimitive(3, UINT8, "field_idx"),
            new FieldDefinitionPrimitive(4, UINT32, "num_value"),
            new FieldDefinitionPrimitive(5, STRING, "text_value"),
            new FieldDefinitionPrimitive(6, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(7, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(8, UINT8, "activity_profile_index"),
            new FieldDefinitionPrimitive(9, ENUM, "type_of_change", SettingsChangeType, 1, 0),
            new FieldDefinitionPrimitive(10, UINT32, "unk_10"),
            new FieldDefinitionPrimitive(11, UINT32, "unk_11"),
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ALARM_SETTINGS() { return new NativeFITMessage(222, "ALARM_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "time", ALARM, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(1, UINT32Z, "repeat"),
            new FieldDefinitionPrimitive(2, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "sound", Tone, 1, 0),
            new FieldDefinitionPrimitive(4, ENUM, "backlight", Bool, 1, 0),
            new FieldDefinitionPrimitive(5, UINT32, "time_created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, STRING, "message"),
            new FieldDefinitionPrimitive(7, UINT8, "snooze"),
            new FieldDefinitionPrimitive(8, ENUM, "label", AlarmLabel, 1, 0),
            new FieldDefinitionPrimitive(11, UINT32, "time_updated", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, ENUM, "smart_wake", Bool, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "quiet_start", Bool, 1, 0),
            new FieldDefinitionPrimitive(20, ENUM, "vibration_pattern"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SET() { return new NativeFITMessage(225, "SET", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "duration", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT16, "repetitions"),
            new FieldDefinitionPrimitive(4, UINT16, "weight", null, 16, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(5, UINT8, "set_type"),
            new FieldDefinitionPrimitive(6, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(7, UINT16, "category", ExerciseCategory, 1, 0),
            new FieldDefinitionPrimitive(8, UINT16, "category_subtype"),
            new FieldDefinitionPrimitive(9, UINT16, "weight_display_unit"),
            new FieldDefinitionPrimitive(10, UINT16, "message_index"),
            new FieldDefinitionPrimitive(11, UINT16, "wkt_step_index"),
            new FieldDefinitionPrimitive(254, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_STRESS_LEVEL() { return new NativeFITMessage(227, "STRESS_LEVEL", List.of(
            new FieldDefinitionPrimitive(0, SINT16, "stress_level_value"),
            new FieldDefinitionPrimitive(1, UINT32, "stress_level_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, SINT8, "average_stress"),
            new FieldDefinitionPrimitive(3, SINT8, "body_energy")
    ));}
    public static NativeFITMessage FIT_MANUAL_STRESS() { return new NativeFITMessage(228, "MANUAL_STRESS", List.of(
            new FieldDefinitionPrimitive(0, SINT16, "stress_level_value"),
            new FieldDefinitionPrimitive(1, UINT32, "stress_level_time", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MAX_MET_DATA() { return new NativeFITMessage(229, "MAX_MET_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "update_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT32, "met_max", null, 65536, 0),
            new FieldDefinitionPrimitive(2, UINT16, "vo2_max", null, 10, 0), // UNIT_ML_KG_MIN
            new FieldDefinitionPrimitive(3, SINT8, "fitness_age", null, 1, 0), // UNIT_YEARS
            new FieldDefinitionPrimitive(5, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "max_met_category"),
            new FieldDefinitionPrimitive(9, ENUM, "calibrated_data", Bool, 1, 0),
            new FieldDefinitionPrimitive(12, ENUM, "hr_source"),
            new FieldDefinitionPrimitive(13, ENUM, "speed_source")
    ));}
    public static NativeFITMessage FIT_NAVIGATION_ALERT() { return new NativeFITMessage(231, "NAVIGATION_ALERT", List.of(
            new FieldDefinitionPrimitive(0, FLOAT32, "distance"),
            new FieldDefinitionPrimitive(1, SINT32, "time"),
            new FieldDefinitionPrimitive(2, ENUM, "status", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "alert")
    ));}
    public static NativeFITMessage FIT_LOAD_HISTORY() { return new NativeFITMessage(232, "LOAD_HISTORY", List.of(
            new FieldDefinitionPrimitive(2, ENUM, "training_status"),
            new FieldDefinitionPrimitive(5, UINT16, "weekly_load"),
            new FieldDefinitionPrimitive(6, UINT16, "target_load_min"),
            new FieldDefinitionPrimitive(7, UINT16, "target_load_max"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_METRICS_TIME() { return new NativeFITMessage(241, "METRICS_TIME", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_MUSIC_INFO() { return new NativeFITMessage(243, "MUSIC_INFO", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, STRING, "title"),
            new FieldDefinitionPrimitive(3, STRING, "artist"),
            new FieldDefinitionPrimitive(4, STRING, "genre"),
            new FieldDefinitionPrimitive(5, UINT16, "duration", null, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DIVE_SETTINGS() { return new NativeFITMessage(258, "DIVE_SETTINGS", List.of(
            new FieldDefinitionPrimitive(0, STRING, "name"),
            new FieldDefinitionPrimitive(1, ENUM, "model"),
            new FieldDefinitionPrimitive(2, UINT8, "gf_low", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, UINT8, "gf_high", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(4, ENUM, "water_type", WaterType, 1, 0),
            new FieldDefinitionPrimitive(5, FLOAT32, "water_density", null, 1, 0), // UNIT_KILOGRAM_PER_QUBIC_METER
            new FieldDefinitionPrimitive(6, UINT8, "po2_warn", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(7, UINT8, "po2_critical", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(8, UINT8, "po2_deco", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(9, ENUM, "safety_stop_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, FLOAT32, "bottom_depth"),
            new FieldDefinitionPrimitive(11, UINT32, "bottom_time"),
            new FieldDefinitionPrimitive(12, ENUM, "apnea_countdown_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(13, UINT32, "apnea_countdown_time"),
            new FieldDefinitionPrimitive(14, ENUM, "backlight_mode"),
            new FieldDefinitionPrimitive(15, UINT8, "backlight_brightness"),
            new FieldDefinitionPrimitive(16, UINT8, "backlight_timeout"),
            new FieldDefinitionPrimitive(17, UINT16, "repeat_dive_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(18, UINT16, "safety_stop_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(19, ENUM, "heart_rate_source_type"),
            new FieldDefinitionPrimitive(20, UINT8, "heart_rate_source"),
            new FieldDefinitionPrimitive(21, UINT16, "travel_gas"),
            new FieldDefinitionPrimitive(22, ENUM, "ccr_low_setpoint_switch_mode"),
            new FieldDefinitionPrimitive(23, UINT8, "ccr_low_setpoint", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(24, UINT32, "ccr_low_setpoint_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(25, ENUM, "ccr_high_setpoint_switch_mode"),
            new FieldDefinitionPrimitive(26, UINT8, "ccr_high_setpoint", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(27, UINT32, "ccr_high_setpoint_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(29, ENUM, "gas_consumption_display"),
            new FieldDefinitionPrimitive(30, ENUM, "up_key_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(31, ENUM, "compass", Bool, 1, 0),
            new FieldDefinitionPrimitive(35, ENUM, "dive_sounds"),
            new FieldDefinitionPrimitive(36, UINT8, "last_stop_multiple", null, 10, 0),
            new FieldDefinitionPrimitive(37, ENUM, "no_fly_time_mode"),
            new FieldDefinitionPrimitive(38, ENUM, "subwave_location", Bool, 1, 0),
            new FieldDefinitionPrimitive(39, ENUM, "subwave_messaging", Bool, 1, 0),
            new FieldDefinitionPrimitive(41, ENUM, "hot_key_1", HotKey, 1, 0),
            new FieldDefinitionPrimitive(42, ENUM, "hot_key_2", HotKey, 1, 0),
            new FieldDefinitionPrimitive(43, ENUM, "hot_key_3", HotKey, 1, 0),
            new FieldDefinitionPrimitive(44, ENUM, "hot_key_4", HotKey, 1, 0),
            new FieldDefinitionPrimitive(45, ENUM, "hot_key_5", HotKey, 1, 0),
            new FieldDefinitionPrimitive(46, ENUM, "hot_key_6", HotKey, 1, 0),
            new FieldDefinitionPrimitive(47, ENUM, "hot_key_7", HotKey, 1, 0),
            new FieldDefinitionPrimitive(48, ENUM, "hot_key_8", HotKey, 1, 0),
            new FieldDefinitionPrimitive(49, ENUM, "hot_key_9", HotKey, 1, 0),
            new FieldDefinitionPrimitive(50, ENUM, "screen_brightness"),
            new FieldDefinitionPrimitive(53, ENUM, "always_on_display_brightness"),
            new FieldDefinitionPrimitive(55, UINT16, "pool_length"),
            new FieldDefinitionPrimitive(56, ENUM, "pool_unit"),
            new FieldDefinitionPrimitive(57, ENUM, "deco_lockout", Bool, 1, 0),
            new FieldDefinitionPrimitive(60, ENUM, "subwave_favorites"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_DIVE_GAS() { return new NativeFITMessage(259, "DIVE_GAS", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "helium_content", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(1, UINT8, "oxygen_content", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, ENUM, "status"),
            new FieldDefinitionPrimitive(3, ENUM, "mode"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_NAVIGATION_EVENT() { return new NativeFITMessage(261, "NAVIGATION_EVENT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "type"),
            new FieldDefinitionPrimitive(1, SINT32, "latitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, SINT32, "longitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(3, UINT32, "data"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DIVE_ALARM() { return new NativeFITMessage(262, "DIVE_ALARM", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(1, SINT32, "time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "alarm_type"),
            new FieldDefinitionPrimitive(4, ENUM, "sound"),
            new FieldDefinitionPrimitive(5, ENUM, "dive_types"),
            new FieldDefinitionPrimitive(6, UINT32, "id"),
            new FieldDefinitionPrimitive(7, ENUM, "popup_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "trigger_on_descent", Bool, 1, 0),
            new FieldDefinitionPrimitive(9, ENUM, "trigger_on_ascent", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, ENUM, "repeating", Bool, 1, 0),
            new FieldDefinitionPrimitive(11, SINT32, "speed", null, 1000, 0), // UNIT_MILES_PER_SECOND
            new FieldDefinitionPrimitive(13, ENUM, "intensity"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_EXERCISE_TITLE() { return new NativeFITMessage(264, "EXERCISE_TITLE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "exercise_category"),
            new FieldDefinitionPrimitive(1, UINT16, "exercise_name"),
            new FieldDefinitionPrimitive(2, STRING, "wkt_step_name"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_AUDIO_PROMPTS() { return new NativeFITMessage(266, "AUDIO_PROMPTS", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "lap_alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, ENUM, "dialect"),
            new FieldDefinitionPrimitive(12, ENUM, "activity_alerts", Bool, 1, 0),
            new FieldDefinitionPrimitive(18, ENUM, "workout_alerts", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_DIVE_SUMMARY() { return new NativeFITMessage(268, "DIVE_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "reference_mesg"),
            new FieldDefinitionPrimitive(1, UINT16, "reference_index"),
            new FieldDefinitionPrimitive(2, UINT32, "avg_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT32, "max_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT32, "surface_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT8, "start_cns", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(6, UINT8, "end_cns", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(7, UINT16, "start_n2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(8, UINT16, "end_n2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(9, UINT16, "o2_toxicity", null, 1, 0), // UNIT_OXYGEN_TOXICITY_UNITs
            new FieldDefinitionPrimitive(10, UINT32, "dive_number"),
            new FieldDefinitionPrimitive(11, UINT32, "bottom_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, UINT16, "avg_pressure_sac", null, 100, 0), // UNIT_BAR_PER_MINUTE
            new FieldDefinitionPrimitive(13, UINT16, "avg_volume_sac", null, 100, 0), // UNIT_LITER_PER_MINUTE
            new FieldDefinitionPrimitive(14, UINT16, "avg_rmv", null, 100, 0), // UNIT_LITER_PER_MINUTE
            new FieldDefinitionPrimitive(15, UINT32, "descent_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(16, UINT32, "ascent_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(17, SINT32, "avg_ascent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(22, UINT32, "avg_descent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(23, UINT32, "max_ascent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(24, UINT32, "max_descent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(25, UINT32, "hang_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SPO2_DATA() { return new NativeFITMessage(269, "SPO2_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "reading_spo2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(1, UINT8, "reading_confidence"),
            new FieldDefinitionPrimitive(2, ENUM, "mode"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_DATA_INFO() { return new NativeFITMessage(273, "SLEEP_DATA_INFO", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "unk_0"),
            new FieldDefinitionPrimitive(1, UINT16, "sample_length", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, ENUM, "unk_3"),
            new FieldDefinitionPrimitive(4, STRING, "version"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_DATA_RAW() { return new NativeFITMessage(274, "SLEEP_DATA_RAW", List.of(
            new FieldDefinitionPrimitive(0, BYTE, "bytes")
    ));}
    public static NativeFITMessage FIT_SLEEP_LEVEL() { return new NativeFITMessage(275, "SLEEP_LEVEL", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sleep_level", SleepLevel, 1, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_END_OF_FILE() { return new NativeFITMessage(276, "END_OF_FILE", List.of(
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MONITORING_ALTITUDE() { return new NativeFITMessage(279, "MONITORING_ALTITUDE", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ACCLIMATIZATION() { return new NativeFITMessage(281, "ACCLIMATIZATION", List.of(
            new FieldDefinitionPrimitive(4, UINT16, "acclimatization_altitude"),
            new FieldDefinitionPrimitive(11, UINT16, "altitude"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DAILY_ALTITUDE() { return new NativeFITMessage(282, "DAILY_ALTITUDE", List.of(
            new FieldDefinitionPrimitive(1, SINT32, "altitude", null, 65536, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_METRIC_RECOVERY() { return new NativeFITMessage(284, "METRIC_RECOVERY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "recovery_minutes", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(1, UINT32, "recovery_start", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_JUMP() { return new NativeFITMessage(285, "JUMP", List.of(
            new FieldDefinitionPrimitive(0, FLOAT32, "distance", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(1, FLOAT32, "height", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(2, UINT8, "rotations"),
            new FieldDefinitionPrimitive(3, FLOAT32, "hang_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, FLOAT32, "score"),
            new FieldDefinitionPrimitive(5, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(6, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, UINT16, "speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(8, UINT32, "enhanced_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ENVIRONMENT() { return new NativeFITMessage(288, "ENVIRONMENT", List.of(
            new FieldDefinitionPrimitive(0, SINT8, "temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(1, SINT8, "humidity", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_AAD_ACCEL_FEATURES() { return new NativeFITMessage(289, "AAD_ACCEL_FEATURES", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "energy_total"),
            new FieldDefinitionPrimitive(2, UINT16, "zero_cross_cnt"),
            new FieldDefinitionPrimitive(3, UINT8, "instance"),
            new FieldDefinitionPrimitive(4, UINT16, "time_above_threshold", null, 25, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_BEAT_INTERVALS() { return new NativeFITMessage(290, "BEAT_INTERVALS", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "time", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TRAINING_BALANCE_RESULTS() { return new NativeFITMessage(294, "TRAINING_BALANCE_RESULTS", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "monthly_load_aerobic_low", null, 65536, 0),
            new FieldDefinitionPrimitive(1, SINT32, "monthly_load_aerobic_high", null, 65536, 0),
            new FieldDefinitionPrimitive(2, SINT32, "monthly_load_anaerobic", null, 65536, 0),
            new FieldDefinitionPrimitive(7, UINT16, "monthly_load_anaerobic_target_min"),
            new FieldDefinitionPrimitive(8, UINT16, "monthly_load_anaerobic_target_max"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_RESPIRATION_RATE() { return new NativeFITMessage(297, "RESPIRATION_RATE", List.of(
            new FieldDefinitionPrimitive(0, SINT16, "respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_ACCELEROMETER_DATA() { return new NativeFITMessage(302, "HSA_ACCELEROMETER_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sampling_interval", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, SINT16, "accel_x", null, 1.024, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(3, SINT16, "accel_y", null, 1.024, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(4, SINT16, "accel_z", null, 1.024, 0), // UNIT_MILLIGRAVITY
            new FieldDefinitionPrimitive(5, UINT32, "timestamp_32k"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_STEP_DATA() { return new NativeFITMessage(304, "HSA_STEP_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "steps", null, 1, 0), // UNIT_STEPS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_SPO2_DATA() { return new NativeFITMessage(305, "HSA_SPO2_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT8, "reading_spo2", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, UINT8, "confidence"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_STRESS_DATA() { return new NativeFITMessage(306, "HSA_STRESS_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT8, "stress_level", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_RESPIRATION_DATA() { return new NativeFITMessage(307, "HSA_RESPIRATION_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT16, "respiration_rate", null, 100, 0), // UNIT_BREATHS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_HEART_RATE_DATA() { return new NativeFITMessage(308, "HSA_HEART_RATE_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT8, "status"),
            new FieldDefinitionPrimitive(2, UINT8, "heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MTB_CX() { return new NativeFITMessage(309, "MTB_CX", List.of(
            new FieldDefinitionPrimitive(1, ENUM, "grit_flow_jump_recording", Bool, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "jump_alerts", Bool, 1, 0)
    ));}
    public static NativeFITMessage FIT_RACE() { return new NativeFITMessage(310, "RACE", List.of(
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(3, UINT32, "goal_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT16, "goal_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(5, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(6, UINT16, "split_count"),
            new FieldDefinitionPrimitive(7, UINT32, "split_distance", null, 100, 0) // UNIT_METER
    ));}
    public static NativeFITMessage FIT_SPLIT_TIME() { return new NativeFITMessage(311, "SPLIT_TIME", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(2, UINT32, "split_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "split_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT16, "split_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(9, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(10, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(11, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(12, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(13, UINT32, "start_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(14, UINT32, "end_altitude", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SPLIT() { return new NativeFITMessage(312, "SPLIT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "split_type"),
            new FieldDefinitionPrimitive(1, UINT32, "total_elapsed_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(4, UINT32, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(7, UINT32, "start_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(9, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(11, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(12, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(13, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(14, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(15, UINT8, "avg_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(16, UINT8, "max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(17, SINT32, "nec_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(18, SINT32, "nec_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(19, SINT32, "swc_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(20, SINT32, "swc_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(21, SINT32, "start_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(22, SINT32, "start_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(23, SINT32, "end_position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(24, SINT32, "end_position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(25, UINT32, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(26, SINT32, "avg_vert_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(27, UINT32, "end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(28, UINT32, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(29, UINT16, "avg_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(30, UINT16, "max_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(31, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(32, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(33, SINT8, "max_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(34, SINT8, "min_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(35, UINT16, "avg_vertical_oscillation", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(36, UINT16, "avg_vertical_ratio", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(37, UINT16, "avg_stance_time", null, 10, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(38, UINT16, "avg_stance_time_balance", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(39, UINT16, "avg_step_length", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(40, UINT16, "avg_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(41, UINT16, "max_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(42, UINT16, "normalized_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(43, UINT16, "left_right_balance"),
            new FieldDefinitionPrimitive(44, UINT32, "time_standing", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(45, SINT8, "avg_left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(46, SINT8, "avg_right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(47, UINT8, "avg_left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(48, UINT8, "avg_left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(49, UINT8, "avg_right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(50, UINT8, "avg_right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(51, UINT16, "avg_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(52, UINT16, "max_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(53, UINT8, "avg_left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(54, UINT8, "avg_right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(55, UINT8, "avg_left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(56, UINT8, "avg_right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(57, UINT8, "avg_combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(58, FLOAT32, "avg_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(59, FLOAT32, "total_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(62, ENUM, "swim_stroke"),
            new FieldDefinitionPrimitive(63, UINT16, "num_active_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(64, UINT16, "avg_swolf"),
            new FieldDefinitionPrimitive(65, UINT16, "avg_stroke_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(66, UINT16, "avg_strokes_per_length", null, 10, 0), // UNIT_STROKES_PER_LENGTH
            new FieldDefinitionPrimitive(67, UINT16, "first_lap_index"),
            new FieldDefinitionPrimitive(68, UINT16, "num_laps"),
            new FieldDefinitionPrimitive(69, ENUM, "climb_grading_scale"),
            new FieldDefinitionPrimitive(70, UINT32, "climb_grade_value"),
            new FieldDefinitionPrimitive(71, ENUM, "status"),
            new FieldDefinitionPrimitive(72, UINT16, "num_falls"),
            new FieldDefinitionPrimitive(73, ENUM, "climb_send", Bool, 1, 0),
            new FieldDefinitionPrimitive(74, UINT32, "start_elevation", null, 5, 500), // UNIT_METER
            new FieldDefinitionPrimitive(75, UINT32, "paceband_target_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(76, UINT32, "paceband_target_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(77, UINT16, "paceband_target_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(78, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(79, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(80, UINT8, "total_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(81, UINT8, "total_fractional_descent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(82, UINT16, "power_guidance_target", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(88, SINT16, "avg_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(89, SINT16, "max_grade", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(90, UINT16, "min_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(92, UINT32, "climbpro_rating"),
            new FieldDefinitionPrimitive(93, UINT32, "avg_grade_adjusted_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(94, UINT16, "avg_stress"),
            new FieldDefinitionPrimitive(95, UINT16, "max_stress"),
            new FieldDefinitionPrimitive(99, UINT16, "avg_vam", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(101, UINT32, "off_course_duration", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(102, UINT32, "max_jump_hang_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(103, FLOAT32, "max_jump_distance", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(104, UINT8, "jump_count"),
            new FieldDefinitionPrimitive(105, UINT32, "pedaling_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(106, UINT32, "cruising_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(107, UINT8, "stamina_potential_start", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(108, UINT8, "stamina_potential_end", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(109, UINT8, "stamina_available_minimum", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(110, UINT32, "total_moving_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(112, ENUM, "dive_section_type"),
            new FieldDefinitionPrimitive(113, UINT32, "avg_ascent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(114, UINT32, "max_ascent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(115, UINT32, "avg_descent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(116, UINT32, "max_descent_rate", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(117, UINT32, "total_ascent_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(118, UINT32, "total_descent_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(119, UINT32, "total_hang_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(120, ENUM, "apnea_discipline"),
            new FieldDefinitionPrimitive(121, UINT32, "avg_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(122, UINT32, "max_depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(124, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(127, UINT32, "surface_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(130, UINT16, "step_speed_loss", null, 100, 0), // UNIT_CENTIMETER_PER_SECOND
            new FieldDefinitionPrimitive(131, UINT16, "step_speed_loss_percentage", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(132, UINT16, "avg_descent_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(133, ENUM, "mtb_trail_rating"),
            new FieldDefinitionPrimitive(135, SINT32, "avg_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(136, SINT32, "max_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(140, SINT32, "normalized_force", null, 1000, 0), // UNIT_NEWTON
            new FieldDefinitionPrimitive(142, UINT8, "total_fractional_cycles", null, 128, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(144, UINT16, "avg_stance_time_percent", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(168, UINT8, "total_anaerobic_training_effect", null, 10, 0),
            new FieldDefinitionPrimitive(169, UINT16, "front_gear_shift_count"),
            new FieldDefinitionPrimitive(170, UINT16, "rear_gear_shift_count"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SPLIT_SUMMARY() { return new NativeFITMessage(313, "SPLIT_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "split_type"),
            new FieldDefinitionPrimitive(1, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(3, UINT16, "num_splits"),
            new FieldDefinitionPrimitive(4, UINT32, "total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT32, "total_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(6, UINT32, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(7, UINT32, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(8, UINT16, "total_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(9, UINT16, "total_descent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(10, UINT8, "avg_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(11, UINT8, "max_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(12, SINT32, "avg_vert_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(13, UINT32, "total_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(14, UINT16, "avg_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(15, UINT16, "max_cadence", null, 128, 0), // UNIT_REVOLUTIONS_PER_MINUTE
            new FieldDefinitionPrimitive(16, UINT32, "total_cycles", null, 1, 0), // UNIT_CYCLES
            new FieldDefinitionPrimitive(17, SINT8, "avg_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(18, SINT8, "max_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(19, SINT8, "min_temperature", null, 1, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(20, UINT16, "avg_vertical_oscillation", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(21, UINT16, "avg_vertical_ratio", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(22, UINT16, "avg_stance_time", null, 10, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(23, UINT16, "avg_stance_time_balance", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(24, UINT16, "avg_step_length", null, 10, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(25, UINT16, "avg_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(26, UINT16, "max_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(27, UINT16, "normalized_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(28, UINT16, "left_right_balance"),
            new FieldDefinitionPrimitive(29, UINT32, "time_standing", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(30, SINT8, "avg_left_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(31, SINT8, "avg_right_pco", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(32, UINT8, "avg_left_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(33, UINT8, "avg_left_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(34, UINT8, "avg_right_power_phase", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(35, UINT8, "avg_right_power_phase_peak", null, 0.7111111, 0), // UNIT_DEGREES
            new FieldDefinitionPrimitive(36, UINT16, "avg_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(37, UINT16, "max_power_position", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(38, UINT8, "avg_left_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(39, UINT8, "avg_right_torque_effectiveness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(40, UINT8, "avg_left_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(41, UINT8, "avg_right_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(42, UINT8, "avg_combined_pedal_smoothness", null, 2, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(43, FLOAT32, "avg_flow", null, 1, 0), // UNIT_FLOW
            new FieldDefinitionPrimitive(44, FLOAT32, "total_grit", null, 1, 0), // UNIT_KILO_GRIT
            new FieldDefinitionPrimitive(47, ENUM, "swim_stroke"),
            new FieldDefinitionPrimitive(48, UINT16, "num_active_lengths", null, 1, 0), // UNIT_LENGTHS
            new FieldDefinitionPrimitive(49, UINT16, "avg_swolf"),
            new FieldDefinitionPrimitive(50, UINT16, "avg_stroke_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(51, UINT16, "avg_strokes_per_length", null, 10, 0), // UNIT_STROKES_PER_LENGTH
            new FieldDefinitionPrimitive(52, UINT16, "avg_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(53, UINT16, "max_ascent", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(54, ENUM, "climb_grading_scale"),
            new FieldDefinitionPrimitive(55, UINT32, "climb_max_grade_value"),
            new FieldDefinitionPrimitive(56, UINT16, "num_falls"),
            new FieldDefinitionPrimitive(58, UINT16, "num_climbs_attempted"),
            new FieldDefinitionPrimitive(59, UINT16, "num_climbs_completed"),
            new FieldDefinitionPrimitive(60, UINT32, "max_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(61, UINT32, "paceband_target_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(62, UINT32, "paceband_target_distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(63, UINT16, "paceband_target_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(64, UINT16, "metabolic_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(65, UINT32, "active_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(66, UINT8, "total_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(67, UINT8, "total_fractional_descent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(68, UINT8, "avg_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(69, UINT8, "max_fractional_ascent", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(71, UINT32, "avg_grade_adjusted_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(72, UINT16, "avg_stress"),
            new FieldDefinitionPrimitive(73, UINT16, "max_stress"),
            new FieldDefinitionPrimitive(76, UINT16, "split_score_card_index"),
            new FieldDefinitionPrimitive(77, UINT32, "total_moving_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(79, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(83, UINT16, "step_speed_loss", null, 100, 0), // UNIT_CENTIMETER_PER_SECOND
            new FieldDefinitionPrimitive(84, UINT16, "step_speed_loss_percentage", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(87, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(91, UINT16, "avg_stance_time_percent", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(101, UINT32, "max_total_timer_time", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HSA_BODY_BATTERY_DATA() { return new NativeFITMessage(314, "HSA_BODY_BATTERY_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT8, "level", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, SINT16, "charged"),
            new FieldDefinitionPrimitive(3, SINT16, "uncharged"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_EVENT() { return new NativeFITMessage(315, "HSA_EVENT", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "event_id"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_CLIMB_PRO() { return new NativeFITMessage(317, "CLIMB_PRO", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(1, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, ENUM, "climb_pro_event"),
            new FieldDefinitionPrimitive(3, UINT16, "climb_number"),
            new FieldDefinitionPrimitive(4, UINT8, "climb_category"),
            new FieldDefinitionPrimitive(5, FLOAT32, "current_dist", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SOLAR_CHARGE() { return new NativeFITMessage(318, "SOLAR_CHARGE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "percent", null, 100, 0),
            new FieldDefinitionPrimitive(1, UINT16, "status"),
            new FieldDefinitionPrimitive(3, UINT32, "gain", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TANK_UPDATE() { return new NativeFITMessage(319, "TANK_UPDATE", List.of(
            new FieldDefinitionPrimitive(0, UINT32Z, "sensor"),
            new FieldDefinitionPrimitive(1, UINT16, "pressure", null, 100, 0), // UNIT_BAR
            new FieldDefinitionPrimitive(2, UINT32, "depth", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_POWER_MODE() { return new NativeFITMessage(321, "POWER_MODE", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "low_battery_alert", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT32, "default_mode"),
            new FieldDefinitionPrimitive(3, UINT32, "auto_enable_time", null, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TANK_SUMMARY() { return new NativeFITMessage(323, "TANK_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT32Z, "sensor"),
            new FieldDefinitionPrimitive(1, UINT16, "start_pressure", null, 100, 0), // UNIT_BAR
            new FieldDefinitionPrimitive(2, UINT16, "end_pressure", null, 100, 0), // UNIT_BAR
            new FieldDefinitionPrimitive(3, UINT32, "volume_used", null, 100, 0), // UNIT_LITER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_GPS_EVENT() { return new NativeFITMessage(326, "GPS_EVENT", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "event_type"),
            new FieldDefinitionPrimitive(1, UINT32, "data"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_GNSS_INITIALIZATION() { return new NativeFITMessage(329, "GNSS_INITIALIZATION", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "position_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(1, SINT32, "position_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, UINT32, "age", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, FLOAT32, "altitude", null, 1, 0), // UNIT_METER
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ECG_SUMMARY() { return new NativeFITMessage(336, "ECG_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "unk_0"),
            new FieldDefinitionPrimitive(1, ENUM, "categorization", EcgRhythmClassification, 1, 0),
            new FieldDefinitionPrimitive(2, FLOAT32, "raw_sample_rate"),
            new FieldDefinitionPrimitive(3, FLOAT32, "smooth_sample_rate"),
            new FieldDefinitionPrimitive(4, UINT32, "ecg_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(5, UINT32, "local_timestamp", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, ENUM, "mounting_side", Side, 1, 0),
            new FieldDefinitionPrimitive(7, FLOAT32, "average_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(10, STRING, "unk_10"),
            new FieldDefinitionPrimitive(11, UINT16, "sample_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, UINT8, "rmssd_hrv", null, 1, 0) // UNIT_MILLISECONDS
    ));}
    public static NativeFITMessage FIT_ECG_RAW_SAMPLE() { return new NativeFITMessage(337, "ECG_RAW_SAMPLE", List.of(
            new FieldDefinitionPrimitive(0, FLOAT32, "value")
    ));}
    public static NativeFITMessage FIT_ECG_SMOOTH_SAMPLE() { return new NativeFITMessage(338, "ECG_SMOOTH_SAMPLE", List.of(
            new FieldDefinitionPrimitive(0, FLOAT32, "value")
    ));}
    public static NativeFITMessage FIT_RACE_PREDICTION() { return new NativeFITMessage(339, "RACE_PREDICTION", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT16, "time_5k", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT16, "time_10k", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT16, "time_half_marathon", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, UINT16, "time_full_marathon", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_ASSESSMENT() { return new NativeFITMessage(346, "SLEEP_ASSESSMENT", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "combined_awake_score"),
            new FieldDefinitionPrimitive(1, UINT8, "awake_time_score"),
            new FieldDefinitionPrimitive(2, UINT8, "awakenings_count_score"),
            new FieldDefinitionPrimitive(3, UINT8, "deep_sleep_score"),
            new FieldDefinitionPrimitive(4, UINT8, "sleep_duration_score"),
            new FieldDefinitionPrimitive(5, UINT8, "light_sleep_score"),
            new FieldDefinitionPrimitive(6, UINT8, "overall_sleep_score"),
            new FieldDefinitionPrimitive(7, UINT8, "sleep_quality_score"),
            new FieldDefinitionPrimitive(8, UINT8, "sleep_recovery_score"),
            new FieldDefinitionPrimitive(9, UINT8, "rem_sleep_score"),
            new FieldDefinitionPrimitive(10, UINT8, "sleep_restlessness_score"),
            new FieldDefinitionPrimitive(11, UINT8, "awakenings_count"),
            new FieldDefinitionPrimitive(12, ENUM, "unk_12"),
            new FieldDefinitionPrimitive(13, ENUM, "unk_13"),
            new FieldDefinitionPrimitive(14, UINT8, "interruptions_score"),
            new FieldDefinitionPrimitive(15, UINT16, "average_stress_during_sleep", null, 100, 0),
            new FieldDefinitionPrimitive(16, ENUM, "unk_16")
    ));}
    public static NativeFITMessage FIT_POWER_GUIDE() { return new NativeFITMessage(352, "POWER_GUIDE", List.of(
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(2, UINT16, "splits"),
            new FieldDefinitionPrimitive(4, UINT32, "created", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(7, FLOAT32, "effort_target"),
            new FieldDefinitionPrimitive(8, FLOAT32, "air_factor"),
            new FieldDefinitionPrimitive(9, FLOAT32, "rolling_resistance"),
            new FieldDefinitionPrimitive(10, UINT16, "rider_weight", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(11, UINT16, "equipment_weight", null, 100, 0), // UNIT_KILOGRAM
            new FieldDefinitionPrimitive(14, UINT32, "duration_target", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(15, FLOAT32, "ftp_target", null, 1, 0) // UNIT_PERCENT
    ));}
    public static NativeFITMessage FIT_POWER_GUIDE_SPLIT() { return new NativeFITMessage(353, "POWER_GUIDE_SPLIT", List.of(
            new FieldDefinitionPrimitive(1, UINT32, "power_target", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, UINT32, "distance", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(3, UINT32, "duration_target", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, SINT32, "start_latitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, SINT32, "start_longitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(8, SINT32, "end_latitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(9, SINT32, "end_longitude", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(10, SINT32, "elevation_change", null, 100, 0), // UNIT_METER
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HOT_KEYS() { return new NativeFITMessage(354, "HOT_KEYS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "hot_key_1", HotKey, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "hot_key_2", HotKey, 1, 0),
            new FieldDefinitionPrimitive(2, ENUM, "hot_key_3", HotKey, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "hot_key_4", HotKey, 1, 0),
            new FieldDefinitionPrimitive(4, ENUM, "hot_key_5", HotKey, 1, 0),
            new FieldDefinitionPrimitive(5, ENUM, "hot_key_6", HotKey, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "hot_key_7", HotKey, 1, 0),
            new FieldDefinitionPrimitive(7, ENUM, "hot_key_8", HotKey, 1, 0)
    ));}
    public static NativeFITMessage FIT_FUNCTIONAL_METRICS() { return new NativeFITMessage(356, "FUNCTIONAL_METRICS", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "unk_0"),
            new FieldDefinitionPrimitive(1, UINT8, "unk_1"),
            new FieldDefinitionPrimitive(2, UINT32, "unk_2"),
            new FieldDefinitionPrimitive(3, UINT32, "unk_3"),
            new FieldDefinitionPrimitive(4, UINT16, "functional_threshold_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(5, UINT8, "unk_5"),
            new FieldDefinitionPrimitive(6, UINT8, "unk_6"),
            new FieldDefinitionPrimitive(7, UINT16, "running_lactate_threshold_power", null, 1, 0), // UNIT_WATT
            new FieldDefinitionPrimitive(8, UINT8, "running_lactate_threshold_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(9, UINT8, "cycling_lactate_threshold_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(10, UINT16, "unk_10"),
            new FieldDefinitionPrimitive(11, ENUM, "unk_11", Bool, 1, 0),
            new FieldDefinitionPrimitive(12, ENUM, "unk_12", Bool, 1, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TRUE_UP_RECOVERY() { return new NativeFITMessage(357, "TRUE_UP_RECOVERY", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "stamina_potential_load", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(1, UINT8, "stamina_potential_distance", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, UINT16, "recovery_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_RACE_EVENT() { return new NativeFITMessage(358, "RACE_EVENT", List.of(
            new FieldDefinitionPrimitive(1, STRING, "event_id"),
            new FieldDefinitionPrimitive(2, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "local_timestamp", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, STRING, "name"),
            new FieldDefinitionPrimitive(5, STRING, "location"),
            new FieldDefinitionPrimitive(6, SINT32, "start_point_lat", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(7, SINT32, "start_point_long", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(10, UINT32, "duration_value"),
            new FieldDefinitionPrimitive(11, ENUM, "duration_units"),
            new FieldDefinitionPrimitive(12, UINT32, "target_value"),
            new FieldDefinitionPrimitive(13, ENUM, "target_units"),
            new FieldDefinitionPrimitive(14, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(15, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(23, ENUM, "goal"),
            new FieldDefinitionPrimitive(24, STRING, "city"),
            new FieldDefinitionPrimitive(26, STRING, "country")
    ));}
    public static NativeFITMessage FIT_TRUE_UP_MOVEMENT() { return new NativeFITMessage(368, "TRUE_UP_MOVEMENT", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "unk_0"),
            new FieldDefinitionPrimitive(1, UINT32, "snapshot_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "snapshot_local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT32, "steps", null, 1, 0), // UNIT_STEPS
            new FieldDefinitionPrimitive(4, UINT32, "ascent", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(5, UINT32, "descent", null, 1, 0), // UNIT_MILLIMETER
            new FieldDefinitionPrimitive(6, UINT16, "total_activity", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(7, UINT16, "moderate_activity", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(8, UINT16, "vigorous_activity", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(9, UINT16, "active_calories", null, 1, 0), // UNIT_KCAL
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TRAINING_READINESS() { return new NativeFITMessage(369, "TRAINING_READINESS", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "training_readiness", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(1, ENUM, "level"),
            new FieldDefinitionPrimitive(2, ENUM, "unk_2"),
            new FieldDefinitionPrimitive(3, ENUM, "unk_3"),
            new FieldDefinitionPrimitive(4, UINT8, "sleep_score"),
            new FieldDefinitionPrimitive(5, UINT8, "unk_5", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(6, ENUM, "unk_6"),
            new FieldDefinitionPrimitive(7, UINT16, "recovery_time", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(8, UINT8, "unk_8", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(9, ENUM, "unk_9"),
            new FieldDefinitionPrimitive(10, UINT8, "unk_10", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(11, ENUM, "unk_11"),
            new FieldDefinitionPrimitive(12, UINT8, "unk_12", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(13, ENUM, "unk_13"),
            new FieldDefinitionPrimitive(14, UINT8, "unk_14", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(15, ENUM, "unk_15"),
            new FieldDefinitionPrimitive(16, UINT8, "unk_16", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(17, ENUM, "unk_17"),
            new FieldDefinitionPrimitive(18, ENUM, "tracked_sleep", Bool, 1, 0),
            new FieldDefinitionPrimitive(19, ENUM, "unk_19"),
            new FieldDefinitionPrimitive(20, UINT32, "local_timestamp", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(21, UINT16, "weekly_hrv_average", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(22, UINT16, "load_acute"),
            new FieldDefinitionPrimitive(25, ENUM, "unk_25"),
            new FieldDefinitionPrimitive(26, ENUM, "unk_26"),
            new FieldDefinitionPrimitive(27, ENUM, "unk_27"),
            new FieldDefinitionPrimitive(28, ENUM, "unk_28"),
            new FieldDefinitionPrimitive(29, ENUM, "unk_29"),
            new FieldDefinitionPrimitive(30, ENUM, "unk_30"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HRV_STATUS_SUMMARY() { return new NativeFITMessage(370, "HRV_STATUS_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "weekly_average", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "last_night_average", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(2, UINT16, "last_night_5_min_high", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(3, UINT16, "baseline_low_upper", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(4, UINT16, "baseline_balanced_lower", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(5, UINT16, "baseline_balanced_upper", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(6, ENUM, "status", HrvStatus, 1, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HRV_VALUE() { return new NativeFITMessage(371, "HRV_VALUE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "value", null, 128, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_RAW_BBI() { return new NativeFITMessage(372, "RAW_BBI", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "data"),
            new FieldDefinitionPrimitive(2, UINT16, "time", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(3, UINT8, "quality"),
            new FieldDefinitionPrimitive(4, UINT8, "gap"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MORNING_REPORT() { return new NativeFITMessage(373, "MORNING_REPORT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "status"),
            new FieldDefinitionPrimitive(2, ENUM, "theme")
    ));}
    public static NativeFITMessage FIT_DEVICE_AUX_BATTERY_INFO() { return new NativeFITMessage(375, "DEVICE_AUX_BATTERY_INFO", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "device_index"),
            new FieldDefinitionPrimitive(1, UINT16, "battery_voltage", null, 256, 0), // UNIT_VOLT
            new FieldDefinitionPrimitive(2, UINT8, "battery_status"),
            new FieldDefinitionPrimitive(3, UINT8, "battery_identifier"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_GYROSCOPE_DATA() { return new NativeFITMessage(376, "HSA_GYROSCOPE_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "timestamp_ms", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(1, UINT16, "sampling_interval", null, 1, 0), // UNIT_1/32768 s
            new FieldDefinitionPrimitive(2, SINT16, "gyro_x", null, 28.57143, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(3, SINT16, "gyro_y", null, 28.57143, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(4, SINT16, "gyro_z", null, 28.57143, 0), // UNIT_DEGREES_PER_SECOND
            new FieldDefinitionPrimitive(5, UINT32, "timestamp_32k", null, 1, 0), // UNIT_1/32768 s
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TRAINING_LOAD() { return new NativeFITMessage(378, "TRAINING_LOAD", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "unk_percent", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, UINT16, "training_load_acute"),
            new FieldDefinitionPrimitive(4, UINT16, "training_load_chronic"),
            new FieldDefinitionPrimitive(5, UINT8, "daily_acute_chronic_workload_ratio", null, 10, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_SCHEDULE() { return new NativeFITMessage(379, "SLEEP_SCHEDULE", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "bed_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "wake_time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SLEEP_RESTLESS_MOMENTS() { return new NativeFITMessage(382, "SLEEP_RESTLESS_MOMENTS", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "sleep_start", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT8, "restless_moments_count"),
            new FieldDefinitionPrimitive(2, UINT8, "durations", null, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_DAILY_SLEEP() { return new NativeFITMessage(384, "DAILY_SLEEP", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "min_heart_rate", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(1, UINT8, "unk_1", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(2, UINT8, "sleep_score", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(3, UINT16, "awake_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(8, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT32, "sleep_start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(10, SINT16, "sleep_start_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(11, UINT32, "sleep_end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(12, SINT16, "sleep_end_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(14, UINT8, "sleep_start_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(15, UINT8, "sleep_end_body_battery_yesterday", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(16, UINT8, "sleep_end_body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(20, SINT8, "sleep_duration_score"),
            new FieldDefinitionPrimitive(22, SINT16, "sleep_pressure"),
            new FieldDefinitionPrimitive(23, SINT8, "sleep_recovery_score"),
            new FieldDefinitionPrimitive(24, UINT16, "sleep_awake_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(25, SINT8, "sleep_quality_score"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_CHRONO_SHOT_SESSION() { return new NativeFITMessage(387, "CHRONO_SHOT_SESSION", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "min_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(1, UINT32, "max_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(2, UINT32, "avg_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(3, UINT16, "shot_count"),
            new FieldDefinitionPrimitive(4, ENUM, "projectile_type"),
            new FieldDefinitionPrimitive(5, UINT32, "grain_weight", null, 10, 0), // UNIT_GRAIN
            new FieldDefinitionPrimitive(6, UINT32, "standard_deviation", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_CHRONO_SHOT_DATA() { return new NativeFITMessage(388, "CHRONO_SHOT_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "shot_speed", null, 1000, 0), // UNIT_METER_PER_SECOND
            new FieldDefinitionPrimitive(1, UINT16, "shot_num"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HSA_CONFIGURATION_DATA() { return new NativeFITMessage(389, "HSA_CONFIGURATION_DATA", List.of(
            new FieldDefinitionPrimitive(0, BYTE, "data"),
            new FieldDefinitionPrimitive(1, UINT8, "data_size"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_JET_LAG_CONFIGURATION() { return new NativeFITMessage(392, "JET_LAG_CONFIGURATION", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "status"),
            new FieldDefinitionPrimitive(1, ENUM, "unk_2")
    ));}
    public static NativeFITMessage FIT_DIVE_APNEA_ALARM() { return new NativeFITMessage(393, "DIVE_APNEA_ALARM", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "depth", null, 1000, 0), // UNIT_METER
            new FieldDefinitionPrimitive(1, SINT32, "time", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, ENUM, "enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(3, ENUM, "alarm_type"),
            new FieldDefinitionPrimitive(4, ENUM, "sound"),
            new FieldDefinitionPrimitive(5, ENUM, "dive_types"),
            new FieldDefinitionPrimitive(6, UINT32, "id"),
            new FieldDefinitionPrimitive(7, ENUM, "popup_enabled", Bool, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "trigger_on_descent", Bool, 1, 0),
            new FieldDefinitionPrimitive(9, ENUM, "trigger_on_ascent", Bool, 1, 0),
            new FieldDefinitionPrimitive(10, ENUM, "repeating", Bool, 1, 0),
            new FieldDefinitionPrimitive(11, SINT32, "speed", null, 1000, 0), // UNIT_MILES_PER_SECOND
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_CPE_STATUS() { return new NativeFITMessage(394, "CPE_STATUS", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "status"),
            new FieldDefinitionPrimitive(1, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SKIN_TEMP_RAW() { return new NativeFITMessage(397, "SKIN_TEMP_RAW", List.of(
            new FieldDefinitionPrimitive(1, FLOAT32, "deviation"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SKIN_TEMP_OVERNIGHT() { return new NativeFITMessage(398, "SKIN_TEMP_OVERNIGHT", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, FLOAT32, "average_deviation"),
            new FieldDefinitionPrimitive(2, FLOAT32, "average_7_day_deviation"),
            new FieldDefinitionPrimitive(3, UINT8, "calibrated_days"),
            new FieldDefinitionPrimitive(4, FLOAT32, "nightly_value"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HRV_STATS() { return new NativeFITMessage(401, "HRV_STATS", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT16, "sleep", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(3, UINT16, "target_min", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(4, UINT16, "target_max", null, 1, 0) // UNIT_MILLISECONDS
    ));}
    public static NativeFITMessage FIT_HILL_SCORE() { return new NativeFITMessage(402, "HILL_SCORE", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "hill_score"),
            new FieldDefinitionPrimitive(1, UINT8, "hill_strength"),
            new FieldDefinitionPrimitive(2, UINT8, "hill_endurance"),
            new FieldDefinitionPrimitive(3, ENUM, "trend"),
            new FieldDefinitionPrimitive(4, ENUM, "level"),
            new FieldDefinitionPrimitive(5, ENUM, "unk_5"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ENDURANCE_SCORE() { return new NativeFITMessage(403, "ENDURANCE_SCORE", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "endurance_score"),
            new FieldDefinitionPrimitive(1, ENUM, "level"),
            new FieldDefinitionPrimitive(2, ENUM, "unk_2"),
            new FieldDefinitionPrimitive(3, UINT16, "lower_bound_intermediate"),
            new FieldDefinitionPrimitive(4, UINT16, "lower_bound_trained"),
            new FieldDefinitionPrimitive(5, UINT16, "lower_bound_well_trained"),
            new FieldDefinitionPrimitive(6, UINT16, "lower_bound_expert"),
            new FieldDefinitionPrimitive(7, UINT16, "lower_bound_superior"),
            new FieldDefinitionPrimitive(8, UINT16, "lower_bound_elite"),
            new FieldDefinitionPrimitive(9, UINT16, "gauge_lower_limit"),
            new FieldDefinitionPrimitive(10, UINT16, "gauge_upper_limit"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_ENDURANCE_CONTRIBUTOR() { return new NativeFITMessage(404, "ENDURANCE_CONTRIBUTOR", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(3, UINT16, "contribution", null, 100, 0),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_HSA_WRIST_TEMPERATURE_DATA() { return new NativeFITMessage(409, "HSA_WRIST_TEMPERATURE_DATA", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "processing_interval", null, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT16, "value", null, 1000, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_DEMAND() { return new NativeFITMessage(410, "SLEEP_DEMAND", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "normal", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(1, UINT16, "demand", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(7, UINT16, "start", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(8, UINT16, "end", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_SUMMARY() { return new NativeFITMessage(411, "SLEEP_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "sleep_score"),
            new FieldDefinitionPrimitive(1, UINT16, "deep_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(2, UINT16, "light_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(3, UINT16, "rem_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(4, UINT16, "awake_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(5, UINT16, "unmeasurable_duration", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(7, UINT32, "sleep_end_timestamp_local", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT32, "sleep_end_timestamp_utc", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(9, UINT32, "sleep_start_timestamp_local", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(10, UINT32, "sleep_start_timestamp_utc", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_NAP_EVENT() { return new NativeFITMessage(412, "NAP_EVENT", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "start_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, SINT16, "start_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(2, UINT32, "end_time", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, SINT16, "end_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(4, ENUM, "feedback"),
            new FieldDefinitionPrimitive(5, ENUM, "is_deleted", Bool, 1, 0),
            new FieldDefinitionPrimitive(6, ENUM, "source"),
            new FieldDefinitionPrimitive(7, UINT32, "update_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_DEVICE_SETTINGS_2() { return new NativeFITMessage(415, "DEVICE_SETTINGS_2", List.of(
            new FieldDefinitionPrimitive(12, ENUM, "nap_alerts"),
            new FieldDefinitionPrimitive(13, ENUM, "find_my_phone_alerts"),
            new FieldDefinitionPrimitive(15, ENUM, "garmin_share"),
            new FieldDefinitionPrimitive(32, ENUM, "map_mode"),
            new FieldDefinitionPrimitive(33, ENUM, "map_theme"),
            new FieldDefinitionPrimitive(36, ENUM, "map_popularity")
    ));}
    public static NativeFITMessage FIT_DIVE_READINESS() { return new NativeFITMessage(418, "DIVE_READINESS", List.of(
            new FieldDefinitionPrimitive(1, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT8, "dive_readiness"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_TIME_ZONE() { return new NativeFITMessage(423, "TIME_ZONE", List.of(
            new FieldDefinitionPrimitive(0, UINT8, "zone"),
            new FieldDefinitionPrimitive(1, UINT8, "region"),
            new FieldDefinitionPrimitive(2, STRING, "name"),
            new FieldDefinitionPrimitive(3, STRING, "abbreviation"),
            new FieldDefinitionPrimitive(4, ENUM, "favorite", Bool, 1, 0),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SUBWAVE_MESSAGE() { return new NativeFITMessage(424, "SUBWAVE_MESSAGE", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "direction"),
            new FieldDefinitionPrimitive(2, STRING, "body"),
            new FieldDefinitionPrimitive(3, STRING, "sender"),
            new FieldDefinitionPrimitive(6, STRING, "receiver"),
            new FieldDefinitionPrimitive(7, UINT32Z, "sender_ant"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_WORKOUT_SCHEDULE() { return new NativeFITMessage(428, "WORKOUT_SCHEDULE", List.of(
            new FieldDefinitionPrimitive(1, UINT16, "workout_index"),
            new FieldDefinitionPrimitive(3, ENUM, "est_benefit"),
            new FieldDefinitionPrimitive(5, UINT8, "est_aerobic_te", null, 10, 0),
            new FieldDefinitionPrimitive(6, UINT8, "est_anaer_te", null, 10, 0),
            new FieldDefinitionPrimitive(7, ENUM, "sport", Sport, 1, 0),
            new FieldDefinitionPrimitive(8, ENUM, "sub_sport", SubSport, 1, 0),
            new FieldDefinitionPrimitive(9, UINT32, "duration", null, 1000, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(10, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_MAX_HR() { return new NativeFITMessage(430, "MAX_HR", List.of(
            new FieldDefinitionPrimitive(0, SINT32, "unk_0"),
            new FieldDefinitionPrimitive(1, SINT32, "unk_1"),
            new FieldDefinitionPrimitive(2, SINT32, "unk_2"),
            new FieldDefinitionPrimitive(3, SINT32, "unk_3"),
            new FieldDefinitionPrimitive(4, UINT16, "unk_4"),
            new FieldDefinitionPrimitive(5, UINT16, "unk_5"),
            new FieldDefinitionPrimitive(6, UINT32, "unk_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(7, UINT8, "max_hr", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(8, UINT8, "max_hr_cycling", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_HR_MINIMUM() { return new NativeFITMessage(431, "HR_MINIMUM", List.of(
            new FieldDefinitionPrimitive(1, UINT16, "day"),
            new FieldDefinitionPrimitive(2, UINT32, "local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT8, "hr_min", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_EVENING_REPORT() { return new NativeFITMessage(436, "EVENING_REPORT", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "status"),
            new FieldDefinitionPrimitive(2, UINT16, "alert_time")
    ));}
    public static NativeFITMessage FIT_TRUE_UP_BODY_BATTERY() { return new NativeFITMessage(464, "TRUE_UP_BODY_BATTERY", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "unk_0"),
            new FieldDefinitionPrimitive(1, UINT32, "snapshot_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(2, UINT32, "snapshot_local_timestamp", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(3, UINT8, "body_battery", null, 1, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(4, SINT8, "unk_4"),
            new FieldDefinitionPrimitive(5, SINT16, "unk_5"),
            new FieldDefinitionPrimitive(6, SINT8, "unk_6"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_RECORD_HIGH_RES() { return new NativeFITMessage(467, "RECORD_HIGH_RES", List.of(
            new FieldDefinitionPrimitive(1, SINT32, "latitudes", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(2, SINT32, "longitudes", COORDINATE, 1, 0), // UNIT_SEMICIRCLES
            new FieldDefinitionPrimitive(4, UINT16, "time_offset", null, 1, 0), // UNIT_MILLISECONDS
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_SLEEP_DISRUPTION_SEVERITY_PERIOD() { return new NativeFITMessage(470, "SLEEP_DISRUPTION_SEVERITY_PERIOD", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "severity"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SLEEP_DISRUPTION_OVERNIGHT_SEVERITY() { return new NativeFITMessage(471, "SLEEP_DISRUPTION_OVERNIGHT_SEVERITY", List.of(
            new FieldDefinitionPrimitive(0, ENUM, "severity"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_METRIC_SUMMARY() { return new NativeFITMessage(493, "METRIC_SUMMARY", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "start", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT32, "end", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(8, UINT8, "hr_min", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(10, UINT8, "daily_hr_min", null, 1, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(251, BYTE, "pad"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_SLEEP_INSIGHT() { return new NativeFITMessage(521, "SLEEP_INSIGHT", List.of(
            new FieldDefinitionPrimitive(0, UINT32, "recording_timestamp", DateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(1, UINT8, "overall_sleep_score"),
            new FieldDefinitionPrimitive(2, SINT32, "rmssd_hrv", null, 65536, 0),
            new FieldDefinitionPrimitive(3, UINT32, "sleep_start_time", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(4, SINT16, "sleep_start_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(5, UINT32, "sleep_end_time", LocalDateTime, 1, 0), // UNIT_SECONDS
            new FieldDefinitionPrimitive(6, SINT16, "sleep_end_timezone_offset", null, 1, 0), // UNIT_MINUTES
            new FieldDefinitionPrimitive(7, SINT8, "skin_temperature_deviation", null, 10, 0), // UNIT_CELSIUS
            new FieldDefinitionPrimitive(8, UINT16, "spo2", null, 100, 0), // UNIT_PERCENT
            new FieldDefinitionPrimitive(9, UINT16, "respiration_rate", null, 100, 0), // UNIT_BREATH_PER_MINUTE
            new FieldDefinitionPrimitive(10, UINT16, "heart_rate", null, 100, 0), // UNIT_BEATS_PER_MINUTE
            new FieldDefinitionPrimitive(11, ENUM, "unk_11"),
            new FieldDefinitionPrimitive(253, UINT32, "timestamp", DateTime, 1, 0) // UNIT_SECONDS
    ));}
    public static NativeFITMessage FIT_GEAR_ITEM() { return new NativeFITMessage(526, "GEAR_ITEM", List.of(
            new FieldDefinitionPrimitive(0, STRING, 37, "UUID", null, 1, 0),
            new FieldDefinitionPrimitive(1, ENUM, "gear_type"),
            new FieldDefinitionPrimitive(2, STRING, "name"),
            new FieldDefinitionPrimitive(3, STRING, "brand"),
            new FieldDefinitionPrimitive(4, STRING, "model"),
            new FieldDefinitionPrimitive(5, ENUM, "usage_tracking"),
            new FieldDefinitionPrimitive(6, UINT32, "max_use_threshold"),
            new FieldDefinitionPrimitive(9, UINT8, "sports"),
            new FieldDefinitionPrimitive(10, UINT8, "sub_sports"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    public static NativeFITMessage FIT_GEAR_COLLECTION() { return new NativeFITMessage(527, "GEAR_COLLECTION", List.of(
            new FieldDefinitionPrimitive(0, UINT16, "gear_items"),
            new FieldDefinitionPrimitive(1, STRING, "name"),
            new FieldDefinitionPrimitive(2, UINT8, "sports"),
            new FieldDefinitionPrimitive(3, UINT8, "sub_sports"),
            new FieldDefinitionPrimitive(254, UINT16, "message_index")
    ));}
    static final SortedMap<Integer, NativeFITMessage> mapKnownMessages() {
        SortedMap<Integer, NativeFITMessage> map = new TreeMap<>();
        NativeFITMessage mesg;
        map.put(0, FIT_FILE_ID);
        map.put(1, FIT_CAPABILITIES);
        map.put(2, FIT_DEVICE_SETTINGS());
        map.put(3, FIT_USER_PROFILE());
        map.put(4, FIT_HRM_PROFILE());
        map.put(5, FIT_SDM_PROFILE());
        map.put(6, FIT_BIKE_PROFILE());
        map.put(7, FIT_ZONES_TARGET());
        map.put(8, FIT_HR_ZONE());
        map.put(9, FIT_POWER_ZONE());
        map.put(10, FIT_MET_ZONE());
        map.put(12, FIT_SPORT());
        map.put(13, FIT_TRAINING_SETTINGS());
        map.put(14, FIT_DATA_SCREEN());
        map.put(15, FIT_GOAL());
        map.put(16, FIT_ALERT());
        map.put(17, FIT_RANGE_ALERT());
        map.put(18, FIT_SESSION());
        map.put(19, FIT_LAP());
        map.put(20, FIT_RECORD());
        map.put(21, FIT_EVENT());
        map.put(22, FIT_DEVICE_USED());
        map.put(23, FIT_DEVICE_INFO());
        map.put(26, FIT_WORKOUT());
        map.put(27, FIT_WORKOUT_STEP());
        map.put(28, FIT_SCHEDULE());
        map.put(29, FIT_LOCATION());
        map.put(30, FIT_WEIGHT_SCALE());
        map.put(31, FIT_COURSE());
        map.put(32, FIT_COURSE_POINT());
        map.put(33, FIT_TOTALS());
        map.put(34, FIT_ACTIVITY());
        map.put(35, FIT_SOFTWARE());
        map.put(37, FIT_FILE_CAPABILITIES());
        map.put(38, FIT_MESG_CAPABILITIES());
        map.put(39, FIT_FIELD_CAPABILITIES());
        map.put(49, FIT_FILE_CREATOR());
        map.put(51, FIT_BLOOD_PRESSURE());
        map.put(53, FIT_SPEED_ZONE());
        map.put(55, FIT_MONITORING());
        map.put(70, FIT_MAP_LAYER());
        map.put(71, FIT_ROUTING());
        map.put(72, FIT_TRAINING_FILE());
        map.put(78, FIT_HRV());
        map.put(79, FIT_USER_METRICS());
        map.put(80, FIT_ANT_RX());
        map.put(81, FIT_ANT_TX());
        map.put(82, FIT_ANT_CHANNEL_ID());
        map.put(89, FIT_OPEN_WATER_EVENT());
        map.put(101, FIT_LENGTH());
        map.put(103, FIT_MONITORING_INFO());
        map.put(104, FIT_BATTERY());
        map.put(105, FIT_PAD());
        map.put(106, FIT_SLAVE_DEVICE());
        map.put(113, FIT_BEST_EFFORT());
        map.put(114, FIT_PERSONAL_RECORD());
        map.put(127, FIT_CONNECTIVITY());
        map.put(128, FIT_WEATHER_CONDITIONS());
        map.put(129, FIT_WEATHER_ALERT());
        map.put(131, FIT_CADENCE_ZONE());
        map.put(132, FIT_HR());
        map.put(138, FIT_FILES());
        map.put(140, FIT_PHYSIOLOGICAL_METRICS());
        map.put(141, FIT_EPO_STATUS());
        map.put(142, FIT_SEGMENT_LAP());
        map.put(143, FIT_MULTISPORT_SETTINGS());
        map.put(144, FIT_MULTISPORT_ACTIVITY());
        map.put(145, FIT_MEMO_GLOB());
        map.put(147, FIT_SENSOR_SETTINGS());
        map.put(148, FIT_SEGMENT_ID());
        map.put(149, FIT_SEGMENT_LEADERBOARD_ENTRY());
        map.put(150, FIT_SEGMENT_POINT());
        map.put(151, FIT_SEGMENT_FILE());
        map.put(152, FIT_METRONOME());
        map.put(158, FIT_WORKOUT_SESSION());
        map.put(159, FIT_WATCHFACE_SETTINGS());
        map.put(160, FIT_GPS_METADATA());
        map.put(161, FIT_CAMERA_EVENT());
        map.put(162, FIT_TIMESTAMP_CORRELATION());
        map.put(164, FIT_GYROSCOPE_DATA());
        map.put(165, FIT_ACCELEROMETER_DATA());
        map.put(167, FIT_THREE_D_SENSOR_CALIBRATION());
        map.put(169, FIT_VIDEO_FRAME());
        map.put(170, FIT_CONNECT_IQ_FIELD());
        map.put(173, FIT_CLUBS());
        map.put(174, FIT_OBDII_DATA());
        map.put(177, FIT_NMEA_SENTENCE());
        map.put(178, FIT_AVIATION_ATTITUDE());
        map.put(184, FIT_VIDEO());
        map.put(185, FIT_VIDEO_TITLE());
        map.put(186, FIT_VIDEO_DESCRIPTION());
        map.put(187, FIT_VIDEO_CLIP());
        map.put(188, FIT_OHR_SETTINGS());
        map.put(189, FIT_WAYPOINT_HANDLING());
        map.put(190, FIT_GOLF_COURSE());
        map.put(191, FIT_GOLF_STATS());
        map.put(192, FIT_SCORE());
        map.put(193, FIT_HOLE());
        map.put(194, FIT_SHOT());
        map.put(195, FIT_INCIDENT_DETECTION());
        map.put(198, FIT_TRUE_UP());
        map.put(200, FIT_EXD_SCREEN_CONFIGURATION());
        map.put(201, FIT_EXD_DATA_FIELD_CONFIGURATION());
        map.put(202, FIT_EXD_DATA_CONCEPT_CONFIGURATION());
        map.put(203, FIT_BIKE_RADAR_PROFILE());
        map.put(206, FIT_FIELD_DESCRIPTION);
        map.put(207, FIT_DEVELOPER_DATA_ID());
        map.put(208, FIT_MAGNETOMETER_DATA());
        map.put(209, FIT_BAROMETER_DATA());
        map.put(210, FIT_ONE_D_SENSOR_CALIBRATION());
        map.put(211, FIT_MONITORING_HR_DATA());
        map.put(216, FIT_TIME_IN_ZONE());
        map.put(217, FIT_SETTINGS_CHANGELOG());
        map.put(222, FIT_ALARM_SETTINGS());
        map.put(225, FIT_SET());
        map.put(227, FIT_STRESS_LEVEL());
        map.put(228, FIT_MANUAL_STRESS());
        map.put(229, FIT_MAX_MET_DATA());
        map.put(231, FIT_NAVIGATION_ALERT());
        map.put(232, FIT_LOAD_HISTORY());
        map.put(241, FIT_METRICS_TIME());
        map.put(243, FIT_MUSIC_INFO());
        map.put(258, FIT_DIVE_SETTINGS());
        map.put(259, FIT_DIVE_GAS());
        map.put(261, FIT_NAVIGATION_EVENT());
        map.put(262, FIT_DIVE_ALARM());
        map.put(264, FIT_EXERCISE_TITLE());
        map.put(266, FIT_AUDIO_PROMPTS());
        map.put(268, FIT_DIVE_SUMMARY());
        map.put(269, FIT_SPO2_DATA());
        map.put(273, FIT_SLEEP_DATA_INFO());
        map.put(274, FIT_SLEEP_DATA_RAW());
        map.put(275, FIT_SLEEP_LEVEL());
        map.put(276, FIT_END_OF_FILE());
        map.put(279, FIT_MONITORING_ALTITUDE());
        map.put(281, FIT_ACCLIMATIZATION());
        map.put(282, FIT_DAILY_ALTITUDE());
        map.put(284, FIT_METRIC_RECOVERY());
        map.put(285, FIT_JUMP());
        map.put(288, FIT_ENVIRONMENT());
        map.put(289, FIT_AAD_ACCEL_FEATURES());
        map.put(290, FIT_BEAT_INTERVALS());
        map.put(294, FIT_TRAINING_BALANCE_RESULTS());
        map.put(297, FIT_RESPIRATION_RATE());
        map.put(302, FIT_HSA_ACCELEROMETER_DATA());
        map.put(304, FIT_HSA_STEP_DATA());
        map.put(305, FIT_HSA_SPO2_DATA());
        map.put(306, FIT_HSA_STRESS_DATA());
        map.put(307, FIT_HSA_RESPIRATION_DATA());
        map.put(308, FIT_HSA_HEART_RATE_DATA());
        map.put(309, FIT_MTB_CX());
        map.put(310, FIT_RACE());
        map.put(311, FIT_SPLIT_TIME());
        map.put(312, FIT_SPLIT());
        map.put(313, FIT_SPLIT_SUMMARY());
        map.put(314, FIT_HSA_BODY_BATTERY_DATA());
        map.put(315, FIT_HSA_EVENT());
        map.put(317, FIT_CLIMB_PRO());
        map.put(318, FIT_SOLAR_CHARGE());
        map.put(319, FIT_TANK_UPDATE());
        map.put(321, FIT_POWER_MODE());
        map.put(323, FIT_TANK_SUMMARY());
        map.put(326, FIT_GPS_EVENT());
        map.put(329, FIT_GNSS_INITIALIZATION());
        map.put(336, FIT_ECG_SUMMARY());
        map.put(337, FIT_ECG_RAW_SAMPLE());
        map.put(338, FIT_ECG_SMOOTH_SAMPLE());
        map.put(339, FIT_RACE_PREDICTION());
        map.put(346, FIT_SLEEP_ASSESSMENT());
        map.put(352, FIT_POWER_GUIDE());
        map.put(353, FIT_POWER_GUIDE_SPLIT());
        map.put(354, FIT_HOT_KEYS());
        map.put(356, FIT_FUNCTIONAL_METRICS());
        map.put(357, FIT_TRUE_UP_RECOVERY());
        map.put(358, FIT_RACE_EVENT());
        map.put(368, FIT_TRUE_UP_MOVEMENT());
        map.put(369, FIT_TRAINING_READINESS());
        map.put(370, FIT_HRV_STATUS_SUMMARY());
        map.put(371, FIT_HRV_VALUE());
        map.put(372, FIT_RAW_BBI());
        map.put(373, FIT_MORNING_REPORT());
        map.put(375, FIT_DEVICE_AUX_BATTERY_INFO());
        map.put(376, FIT_HSA_GYROSCOPE_DATA());
        map.put(378, FIT_TRAINING_LOAD());
        map.put(379, FIT_SLEEP_SCHEDULE());
        map.put(382, FIT_SLEEP_RESTLESS_MOMENTS());
        map.put(384, FIT_DAILY_SLEEP());
        map.put(387, FIT_CHRONO_SHOT_SESSION());
        map.put(388, FIT_CHRONO_SHOT_DATA());
        map.put(389, FIT_HSA_CONFIGURATION_DATA());
        map.put(392, FIT_JET_LAG_CONFIGURATION());
        map.put(393, FIT_DIVE_APNEA_ALARM());
        map.put(394, FIT_CPE_STATUS());
        map.put(397, FIT_SKIN_TEMP_RAW());
        map.put(398, FIT_SKIN_TEMP_OVERNIGHT());
        map.put(401, FIT_HRV_STATS());
        map.put(402, FIT_HILL_SCORE());
        map.put(403, FIT_ENDURANCE_SCORE());
        map.put(404, FIT_ENDURANCE_CONTRIBUTOR());
        map.put(409, FIT_HSA_WRIST_TEMPERATURE_DATA());
        map.put(410, FIT_SLEEP_DEMAND());
        map.put(411, FIT_SLEEP_SUMMARY());
        map.put(412, FIT_NAP_EVENT());
        map.put(415, FIT_DEVICE_SETTINGS_2());
        map.put(418, FIT_DIVE_READINESS());
        map.put(423, FIT_TIME_ZONE());
        map.put(424, FIT_SUBWAVE_MESSAGE());
        map.put(428, FIT_WORKOUT_SCHEDULE());
        map.put(430, FIT_MAX_HR());
        map.put(431, FIT_HR_MINIMUM());
        map.put(436, FIT_EVENING_REPORT());
        map.put(464, FIT_TRUE_UP_BODY_BATTERY());
        map.put(467, FIT_RECORD_HIGH_RES());
        map.put(470, FIT_SLEEP_DISRUPTION_SEVERITY_PERIOD());
        map.put(471, FIT_SLEEP_DISRUPTION_OVERNIGHT_SEVERITY());
        map.put(493, FIT_METRIC_SUMMARY());
        map.put(521, FIT_SLEEP_INSIGHT());
        map.put(526, FIT_GEAR_ITEM());
        map.put(527, FIT_GEAR_COLLECTION());
        return map;
    }
}
