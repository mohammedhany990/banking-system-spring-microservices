package com.bankingsystem.notification;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.bankingsystem.notification.config.NotificationFailureAdvice;
import com.bankingsystem.notification.controller.NotificationController;
import com.bankingsystem.notification.dto.NotificationDto;
import com.bankingsystem.notification.entity.Notification;
import com.bankingsystem.notification.helper.NotificationMapper;
import com.bankingsystem.notification.repository.NotificationRepository;
import com.bankingsystem.notification.service.NotificationDeliveryService;
import com.bankingsystem.notification.service.NotificationPublisher;
import com.bankingsystem.notification.service.NotificationService;
import com.bankingsystem.security.InternalCall;
import com.bankingsystem.security.InternalCallToken;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class NotificationTypeValidationTest {

    /** Every notification here is raised by a service, which is who the endpoint expects. */
    private static final String SERVICE_TOKEN = "test-only-internal-service-token-0123456789";

    private NotificationRepository repository;
    private NotificationMapper mapper;
    private NotificationPublisher publisher;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        repository = mock(NotificationRepository.class);
        mapper = mock(NotificationMapper.class);
        publisher = mock(NotificationPublisher.class);

        NotificationService service = new NotificationService(repository, mapper, publisher);
        NotificationController controller = new NotificationController(service, publisher,
                mock(NotificationDeliveryService.class), "test-only-notification-token-0123456789abcdef",
                new InternalCallToken(SERVICE_TOKEN));

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new NotificationFailureAdvice(new SimpleMeterRegistry()))
                .build();

        when(mapper.toEntity(any())).thenReturn(Notification.builder()
                .customerId(1L)
                .customerEmail("customer@example.com")
                .title("Your statement is ready")
                .message("Open the app to read it")
                .build());
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
        when(mapper.toDto(any())).thenReturn(NotificationDto.builder().build());
    }

    @Test
    void anUnknownTypeIsRefusedAsABadRequestThatNamesTheProblem() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                .header(InternalCall.HEADER, SERVICE_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":1,"customerEmail":"customer@example.com","title":"Hi","message":"There","type":"NOT_A_TYPE"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("NOTIFICATION_TYPE_INVALID"));
    }

    @Test
    void aMissingTypeIsRefusedTheSameWay() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                .header(InternalCall.HEADER, SERVICE_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":1,"customerEmail":"customer@example.com","title":"Hi","message":"There"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void aTypeTheServiceKnowsIsStillAccepted() throws Exception {
        mockMvc.perform(post("/api/v1/notifications")
                .header(InternalCall.HEADER, SERVICE_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"customerId":1,"customerEmail":"customer@example.com","title":"Hi","message":"There","type":"card"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));
    }
}
