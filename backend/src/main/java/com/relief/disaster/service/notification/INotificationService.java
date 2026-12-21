package com.relief.disaster.service.notification;

import com.relief.disaster.dto.notification.NotificationDtos.NotificationCommand;
import com.relief.disaster.entity.NotificationRecord;
import com.relief.disaster.entity.enums.NotificationChannel;

public interface INotificationService {
    NotificationChannel getChannel();
    NotificationRecord send(NotificationCommand command);
}
