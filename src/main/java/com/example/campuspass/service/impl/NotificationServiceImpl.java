package com.example.campuspass.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.entity.Notification;
import com.example.campuspass.mapper.NotificationMapper;
import com.example.campuspass.service.INotificationService;
import org.springframework.stereotype.Service;

@Service
public class NotificationServiceImpl extends ServiceImpl<NotificationMapper, Notification>
        implements INotificationService {

}
