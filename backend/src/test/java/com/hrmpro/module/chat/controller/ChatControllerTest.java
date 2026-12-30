package com.hrmpro.module.chat.controller;

import com.hrmpro.common.service.MinioService;
import com.hrmpro.module.auth.repository.UserRepository;
import com.hrmpro.module.chat.dto.ChatMessageDto;
import com.hrmpro.module.chat.document.ChatMessage;
import com.hrmpro.module.chat.repository.ChatMessageMongoRepository;
import com.hrmpro.module.chat.service.AiAssistantService;
import com.hrmpro.module.employee.entity.Employee;
import com.hrmpro.module.employee.repository.EmployeeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.security.Principal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("ChatController Unit Tests")
class ChatControllerTest {

    @Mock private ChatMessageMongoRepository chatMessageRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private UserRepository userRepository;
    @Mock private SimpMessagingTemplate messagingTemplate;
    @Mock private MinioService minioService;
    @Mock private AiAssistantService aiAssistantService;

    @Test
    @DisplayName("sendMessage — receiver AI bot thì route qua assistant và lưu phản hồi bot")
    void sendMessage_ToAiBot_RoutesToAssistant() {
        ChatController controller = new ChatController(
                chatMessageRepository,
                employeeRepository,
                userRepository,
                messagingTemplate,
                minioService,
                aiAssistantService
        );
        Employee sender = Employee.builder()
                .id(10L)
                .firstName("An")
                .lastName("Nguyen")
                .status("ACTIVE")
                .build();

        when(employeeRepository.findById(10L)).thenReturn(Optional.of(sender));
        when(aiAssistantService.answerSelfServiceQuestion(10L, "Tôi còn bao nhiêu ngày phép?"))
                .thenReturn("Bạn còn 9 ngày phép năm.");
        when(chatMessageRepository.save(any(ChatMessage.class))).thenAnswer(invocation -> {
            ChatMessage message = invocation.getArgument(0);
            if (message.getSenderId().equals(AiAssistantService.AI_BOT_ID)) {
                message.setId("bot-message");
            } else {
                message.setId("user-message");
            }
            return message;
        });

        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();
        accessor.setUser((Principal) () -> "employee1");

        controller.sendMessage(ChatMessageDto.builder()
                .senderId(10L)
                .receiverId(AiAssistantService.AI_BOT_ID)
                .content("Tôi còn bao nhiêu ngày phép?")
                .build(), accessor);

        ArgumentCaptor<ChatMessage> savedCaptor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(chatMessageRepository, org.mockito.Mockito.times(2)).save(savedCaptor.capture());
        assertThat(savedCaptor.getAllValues().get(0).getSenderId()).isEqualTo(10L);
        assertThat(savedCaptor.getAllValues().get(0).getReceiverId()).isEqualTo(AiAssistantService.AI_BOT_ID);
        assertThat(savedCaptor.getAllValues().get(1).getSenderId()).isEqualTo(AiAssistantService.AI_BOT_ID);
        assertThat(savedCaptor.getAllValues().get(1).getReceiverId()).isEqualTo(10L);
        assertThat(savedCaptor.getAllValues().get(1).getIsRead()).isTrue();

        ArgumentCaptor<ChatMessageDto> responseCaptor = ArgumentCaptor.forClass(ChatMessageDto.class);
        verify(messagingTemplate).convertAndSendToUser(org.mockito.Mockito.eq("employee1"), org.mockito.Mockito.eq("/queue/chat"), responseCaptor.capture());
        assertThat(responseCaptor.getValue().getSenderId()).isEqualTo(AiAssistantService.AI_BOT_ID);
        assertThat(responseCaptor.getValue().getContent()).contains("9 ngày phép");
    }
}
