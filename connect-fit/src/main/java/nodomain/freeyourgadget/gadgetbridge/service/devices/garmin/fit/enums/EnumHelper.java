/*  Copyright (C) 2026 Thomas Kuehne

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

package nodomain.freeyourgadget.gadgetbridge.service.devices.garmin.fit.enums;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

public enum EnumHelper {
    ;

    // Igor Connect : sans Android ni ressources, le libellé est une chaîne (la clé de la ressource de Gadgetbridge) et
    // l'énumération se nomme elle-même, comme Gadgetbridge le fait quand la ressource manque.
    public static String getString(@Nullable final String label, @NonNull final Enum<?> fallback) {
        return fallback.name();
    }
}
