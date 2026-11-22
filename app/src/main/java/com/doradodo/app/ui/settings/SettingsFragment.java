package com.doradodo.app.ui.settings;

import android.Manifest;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.chip.Chip;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.doradodo.app.R;
import com.doradodo.app.data.local.entity.UserSettingsEntity;
import com.doradodo.app.data.local.prefs.AppPreferences;
import com.doradodo.app.databinding.FragmentSettingsBinding;
import com.doradodo.app.service.reminder.NotificationHelper;
import com.doradodo.app.service.reminder.ReminderScheduler;
import com.doradodo.app.service.sync.SyncScheduler;
import com.doradodo.app.utils.SoundManager;
import com.doradodo.app.ui.common.PullToRefresh;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.Locale;

import javax.inject.Inject;

import dagger.hilt.android.AndroidEntryPoint;

/** Settings page opened from Profile: reminders, learning goals, AI Agent connection, sync and sign-out. */
@AndroidEntryPoint
public class SettingsFragment extends Fragment {

    @Inject
    AppPreferences preferences;

    @Inject
    SoundManager soundManager;

    private FragmentSettingsBinding binding;
    private SettingsViewModel viewModel;
    private SwipeRefreshLayout refreshLayout;
    private UserSettingsEntity currentSettings;
    private boolean bindingSettings;

    private final ActivityResultLauncher<String> notificationPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    turnReminderOn();
                } else {
                    binding.notifSwitch.setChecked(false);
                    Toast.makeText(requireContext(), R.string.profile_notification_denied, Toast.LENGTH_LONG).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        refreshLayout = PullToRefresh.wrap(requireContext(), binding.getRoot(), binding.settingsScroll, this::onRefresh);
        return refreshLayout;
    }

    private void onRefresh() {
        viewModel.refresh(success -> PullToRefresh.finish(refreshLayout, success, binding == null ? null : binding.getRoot()));
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(SettingsViewModel.class);

        binding.backButton.setOnClickListener(v -> NavHostFragment.findNavController(this).navigateUp());

        binding.soundSwitch.setOnCheckedChangeListener(this::onSoundToggled);
        binding.notifSwitch.setOnCheckedChangeListener(this::onNotificationsToggled);
        binding.reminderTimeButton.setOnClickListener(v -> pickReminderTime());
        buildGoalChips();
        binding.minutesGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (bindingSettings || currentSettings == null || checkedIds.isEmpty()) {
                return;
            }
            Chip chip = group.findViewById(checkedIds.get(0));
            currentSettings.targetLearningWords = (Integer) chip.getTag();
            save();
        });

        binding.syncButton.setOnClickListener(v -> {
            SyncScheduler.syncNow(requireContext());
            Toast.makeText(requireContext(), R.string.profile_sync_started, Toast.LENGTH_SHORT).show();
        });
        binding.logoutButton.setOnClickListener(v -> {
            viewModel.signOut();
            Toast.makeText(requireContext(), R.string.profile_sign_out_done, Toast.LENGTH_SHORT).show();
            NavHostFragment.findNavController(this).navigate(R.id.action_settings_to_auth);
        });

        viewModel.settings().observe(getViewLifecycleOwner(), this::bindSettings);
    }

    private void bindSettings(UserSettingsEntity settings) {
        if (settings == null || binding == null) {
            return;
        }
        currentSettings = settings;
        bindingSettings = true;
        binding.soundSwitch.setChecked(settings.soundFxEnabled);
        binding.notifSwitch.setChecked(settings.notificationsEnabled);
        for (int i = 0; i < binding.minutesGroup.getChildCount(); i++) {
            Chip chip = (Chip) binding.minutesGroup.getChildAt(i);
            if ((Integer) chip.getTag() == settings.targetLearningWords) {
                binding.minutesGroup.check(chip.getId());
            }
        }
        binding.reminderTimeButton.setText(getString(R.string.profile_reminder_time,
                settings.dailyReminderTime.substring(0, 5)));
        bindingSettings = false;
    }

    private void onSoundToggled(CompoundButton button, boolean checked) {
        soundManager.setEnabled(checked);
        if (!bindingSettings && currentSettings != null) {
            currentSettings.soundFxEnabled = checked;
            save();
        }
    }

    private void onNotificationsToggled(CompoundButton button, boolean checked) {
        if (bindingSettings || currentSettings == null) {
            return;
        }
        currentSettings.notificationsEnabled = checked;
        save();
        if (!checked) {
            preferences.saveReminder(false, preferences.getReminderHour(), preferences.getReminderMinute());
            ReminderScheduler.cancel(requireContext());
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && !NotificationHelper.hasNotificationPermission(requireContext())) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
            return;
        }
        turnReminderOn();
    }

    private void turnReminderOn() {
        preferences.saveReminder(true, preferences.getReminderHour(), preferences.getReminderMinute());
        ReminderScheduler.schedule(requireContext(), preferences.getReminderHour(), preferences.getReminderMinute());
    }

    private void pickReminderTime() {
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(preferences.getReminderHour())
                .setMinute(preferences.getReminderMinute())
                .setTitleText(R.string.profile_reminder_time_title)
                .build();
        picker.addOnPositiveButtonClickListener(v -> {
            int hour = picker.getHour();
            int minute = picker.getMinute();
            if (currentSettings != null) {
                currentSettings.dailyReminderTime = String.format(Locale.ROOT, "%02d:%02d:00", hour, minute);
                save();
            }
            preferences.saveReminder(preferences.isReminderEnabled(), hour, minute);
            if (preferences.isReminderEnabled()) {
                ReminderScheduler.schedule(requireContext(), hour, minute);
            }
            binding.reminderTimeButton.setText(getString(R.string.profile_reminder_time,
                    String.format(Locale.ROOT, "%02d:%02d", hour, minute)));
        });
        picker.show(getChildFragmentManager(), "reminder_time");
    }

    private void save() {
        if (currentSettings != null) {
            viewModel.saveSettings(currentSettings);
        }
    }

    /** One single-choice chip per daily word goal; the goal itself is kept in the chip's tag. */
    private void buildGoalChips() {
        for (int words : UserSettingsEntity.WORD_GOALS) {
            Chip chip = new Chip(requireContext());
            chip.setId(View.generateViewId());
            chip.setCheckable(true);
            chip.setTag(words);
            chip.setText(getString(R.string.goal_words_format, words));
            binding.minutesGroup.addView(chip);
        }
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
