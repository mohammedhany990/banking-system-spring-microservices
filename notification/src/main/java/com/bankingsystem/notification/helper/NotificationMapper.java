package com.bankingsystem.notification.helper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;
import org.mapstruct.factory.Mappers;

import com.bankingsystem.notification.dto.CreateNotificationDto;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.dto.UpdateNotificationReadStatusDto;
import com.bankingsystem.notification.entity.Notification;

//@Mapper(componentModel = "spring")
// public interface NotificationMapper {

//     NotificationMapper INSTANCE = Mappers.getMapper(NotificationMapper.class);

//     NotificationDto toDto(Notification notification);

//     Notification toEntity(CreateNotificationDto dto);

//     List<NotificationDto> toDtoList(List<Notification> notifications);

// }
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface NotificationMapper {

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "read", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "updatedAt", ignore = true)
    @Mapping(target = "type", ignore = true)
    @Mapping(target = "detailParams", source = "params")
    Notification toEntity(CreateNotificationDto dto);

    /** The facts travel as pairs on the row, and come back as a map a screen can fill a sentence from. */
    default String toDetailParams(java.util.Map<String, String> params) {
        if (params == null || params.isEmpty()) {
            return null;
        }
        StringBuilder joined = new StringBuilder();
        params.forEach((name, value) -> {
            if (name == null || value == null) {
                return;
            }
            if (joined.length() > 0) {
                joined.append('\u001f');
            }
            joined.append(name).append('=').append(value);
        });
        return joined.length() == 0 ? null : joined.toString();
    }

    default java.util.Map<String, String> toParams(String detailParams) {
        java.util.Map<String, String> facts = new java.util.LinkedHashMap<>();
        if (detailParams == null || detailParams.isBlank()) {
            return facts;
        }
        for (String pair : detailParams.split("\u001f")) {
            int split = pair.indexOf('=');
            if (split > 0) {
                facts.put(pair.substring(0, split), pair.substring(split + 1));
            }
        }
        return facts;
    }

    // The message catalogue's entry, its facts and the language are not kept on the row: the
    // inbox entry is the composed text, and the email is written from what the sender passed.
    @Mapping(target = "template", ignore = true)
    @Mapping(target = "params", source = "detailParams")
    @Mapping(target = "language", ignore = true)
    NotificationDto toDto(Notification notification);

    List<NotificationDto> toDtoList(List<Notification> notifications);
}
