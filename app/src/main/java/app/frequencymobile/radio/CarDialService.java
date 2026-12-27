package app.frequencymobile.radio;

import android.content.Intent;
import android.content.pm.ApplicationInfo;
import androidx.annotation.NonNull;
import androidx.car.app.CarAppService;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.car.app.validation.HostValidator;

/** Entry point of the station dial on the car display. Playback stays in {@link RadioService}. */
public final class CarDialService extends CarAppService {
    @Override public @NonNull HostValidator createHostValidator() {
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR;
        }
        return new HostValidator.Builder(getApplicationContext())
                .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();
    }

    @Override public @NonNull Session onCreateSession() {
        return new Session() {
            @Override public @NonNull Screen onCreateScreen(@NonNull Intent intent) {
                return new CarDialScreen(getCarContext());
            }
        };
    }
}
