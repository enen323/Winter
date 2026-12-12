package com.example.campuspass.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.example.campuspass.entity.EventOutbox;
import com.example.campuspass.mapper.EventOutboxMapper;
import com.example.campuspass.service.IEventOutboxService;
import org.springframework.stereotype.Service;

@Service
public class EventOutboxServiceImpl extends ServiceImpl<EventOutboxMapper, EventOutbox>
        implements IEventOutboxService {

}
