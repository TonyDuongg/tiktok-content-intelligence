package com.tiktok.intelligence.service.ai;

import com.tiktok.intelligence.domain.entity.*;
import com.tiktok.intelligence.domain.enums.JobStatus;
import com.tiktok.intelligence.domain.enums.JobType;
import com.tiktok.intelligence.domain.enums.ScriptStatus;
import com.tiktok.intelligence.domain.enums.UserRole;
import com.tiktok.intelligence.dto.ai.GeneratedScriptDto;
import com.tiktok.intelligence.dto.request.DirectGenerateScriptRequest;
import com.tiktok.intelligence.dto.response.ScriptDetailResponse;
import com.tiktok.intelligence.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiScriptServiceTest {

    @Mock
    private AiScriptGeneratorClient aiClient;

    @Mock
    private AiScriptRepository scriptRepository;

    @Mock
    private ScriptReferenceVideoRepository referenceVideoRepository;

    @Mock
    private TikTokVideoRepository videoRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private MultiProviderAiService multiProviderAi;

    private AiScriptService aiScriptService;

    @BeforeEach
    void setUp() {
        lenient().when(aiClient.supports("mock")).thenReturn(true);

        aiScriptService = new AiScriptService(
                List.of(aiClient),
                scriptRepository,
                referenceVideoRepository,
                videoRepository,
                categoryRepository,
                userRepository,
                multiProviderAi,
                org.springframework.transaction.support.TransactionOperations.withoutTransaction()
        );
        ReflectionTestUtils.setField(aiScriptService, "activeProvider", "mock");
    }

    @Test
    @DisplayName("Verify generating and saving AI script for analysis job")
    void testGenerateAndSaveScriptForJob() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("creator@example.com")
                .role(UserRole.ROLE_USER)
                .build();

        Category category = Category.builder()
                .id(1L)
                .name("Mỹ phẩm & Skincare")
                .slug("my-pham-skincare")
                .build();

        AnalysisJob job = AnalysisJob.builder()
                .id(UUID.randomUUID())
                .user(user)
                .jobType(JobType.ANALYZE_AND_GENERATE_SCRIPT)
                .status(JobStatus.PROCESSING)
                .filterParams(Map.of("categoryId", 1L, "targetAudience", "Da dầu mụn"))
                .build();

        TikTokVideo video = TikTokVideo.builder()
                .id(100L)
                .tiktokVideoId("vid_100")
                .videoUrl("https://tiktok.com/@test/100")
                .caption("Kem chống nắng chân ái")
                .viewCount(200000L)
                .engagementRate(new BigDecimal("9.500"))
                .build();

        when(categoryRepository.findById(1L)).thenReturn(Optional.of(category));
        when(videoRepository.findTopViralVideosByNiche(eq(1L), any(Pageable.class))).thenReturn(List.of(video));

        GeneratedScriptDto generatedDto = new GeneratedScriptDto(
                "3 Lỗi thoa kem chống nắng",
                "Da dầu mụn",
                "Đừng thoa trực tiếp lên da!",
                "Thoa dưỡng lót trước 5 phút...",
                "Lưu video ngay!",
                "Góc quay cận cảnh",
                List.of("#skincare", "#lamdep"),
                30,
                "claude-3-5-sonnet"
        );
        when(aiClient.generateScript(anyString(), anyString(), anyString(), anyList())).thenReturn(generatedDto);

        when(scriptRepository.save(any(AiScript.class))).thenAnswer(i -> {
            AiScript s = i.getArgument(0);
            s.setId(42L);
            return s;
        });

        when(referenceVideoRepository.save(any(ScriptReferenceVideo.class))).thenAnswer(i -> i.getArgument(0));

        AiScript savedScript = aiScriptService.generateAndSaveScriptForJob(job);

        assertThat(savedScript).isNotNull();
        assertThat(savedScript.getTitle()).isEqualTo("3 Lỗi thoa kem chống nắng");
        assertThat(savedScript.getHook3s()).isEqualTo("Đừng thoa trực tiếp lên da!");

        verify(scriptRepository, times(1)).save(any(AiScript.class));
        verify(referenceVideoRepository, times(1)).save(any(ScriptReferenceVideo.class));
    }

    @Test
    @DisplayName("Verify generating direct script by topic")
    void testGenerateDirectScript() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .email("creator@example.com")
                .build();

        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(user));

        GeneratedScriptDto generatedDto = new GeneratedScriptDto(
                "Bí quyết phối đồ mùa đông",
                "Gen Z",
                "Mặc sao cho ngầu?",
                "Kết hợp áo blazer và hoodie...",
                "Follow để nhận thêm outfit!",
                "Nhạc lofi",
                List.of("#fashion", "#outfit"),
                30,
                "mock-model"
        );
        when(aiClient.generateScript(anyString(), anyString(), anyString(), anyList(), eq(60))).thenReturn(generatedDto);

        when(scriptRepository.save(any(AiScript.class))).thenAnswer(i -> {
            AiScript s = i.getArgument(0);
            s.setId(99L);
            return s;
        });

        DirectGenerateScriptRequest request = new DirectGenerateScriptRequest(
                null, "Thời trang mùa đông", "Gen Z", "Trẻ trung", List.of(), null
        );

        ScriptDetailResponse response = aiScriptService.generateDirectScript("creator@example.com", request);

        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(99L);
        assertThat(response.title()).isEqualTo("Bí quyết phối đồ mùa đông");
        assertThat(response.scriptStructure().hook3s()).isEqualTo("Mặc sao cho ngầu?");
        assertThat(response.requestedDurationSeconds()).isEqualTo(60);
    }

    @Test
    void explicitProviderSelectionPersistsTheReturnedModelAndDoesNotUseTheDefaultClient() {
        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(User.builder().email("creator@example.com").build()));
        var choice = new AiSelection("openai", "gpt-selected", "request-only-key");
        when(multiProviderAi.generate(eq(choice), anyString(), any(), any(), anyList(), eq(30)))
                .thenReturn(new GeneratedScriptDto("Desk tips", "Students", "Hook", "Body", "Save", "Desk shot", List.of(), 30, "openai-gpt-returned"));
        when(scriptRepository.save(any())).thenAnswer(i -> { AiScript s = i.getArgument(0); s.setId(100L); return s; });
        var result = aiScriptService.generateDirectScript("creator@example.com", new DirectGenerateScriptRequest(null, "Desk tips", "Students", "Clear", List.of(), 30), choice);
        assertThat(result.aiModelUsed()).isEqualTo("openai-gpt-returned");
        verify(aiClient, never()).generateScript(anyString(), any(), any(), anyList(), anyInt());
    }

    @Test
    @DisplayName("Verify updating script status to FAVORITE")
    void testUpdateScriptStatus() {
        AiScript script = AiScript.builder()
                .id(50L)
                .user(User.builder().email("creator@example.com").build())
                .title("Test Script")
                .status(ScriptStatus.DRAFT)
                .hook3s("Hook")
                .bodyContent("Body")
                .callToAction("CTA")
                .build();

        when(scriptRepository.findById(50L)).thenReturn(Optional.of(script));
        when(scriptRepository.save(any(AiScript.class))).thenAnswer(i -> i.getArgument(0));
        when(referenceVideoRepository.findByScriptId(50L)).thenReturn(List.of());

        ScriptDetailResponse response = aiScriptService.updateScriptStatus(50L, ScriptStatus.FAVORITE, "creator@example.com");

        assertThat(response.status()).isEqualTo(ScriptStatus.FAVORITE);
        verify(scriptRepository, times(1)).save(script);
    }

    @Test
    void directGenerationKeepsTopicAndPersistsSelectedReferences() {
        User user = User.builder().email("creator@example.com").build();
        Category category = Category.builder().id(4L).name("Công nghệ").build();
        TikTokVideo video = TikTokVideo.builder().id(7L).tiktokVideoId("video7").build();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(categoryRepository.findById(4L)).thenReturn(Optional.of(category));
        when(videoRepository.findAllById(List.of(7L))).thenReturn(List.of(video));
        when(aiClient.generateScript(anyString(), anyString(), anyString(), anyList(), anyInt())).thenReturn(
                new GeneratedScriptDto("Mẹo điện thoại", "Sinh viên", "Hook", "Body", "CTA", "Cues", List.of(), 45, "mock-template"));
        when(scriptRepository.save(any())).thenAnswer(i -> {
            AiScript script = i.getArgument(0); script.setId(10L); return script;
        });
        when(referenceVideoRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        var response = aiScriptService.generateDirectScript(user.getEmail(), new DirectGenerateScriptRequest(
                4L, "  Sắp xếp màn hình điện thoại  ", "Sinh viên", "Rõ ràng", List.of(7L, 7L), 120));

        verify(aiClient).generateScript(eq("Sắp xếp màn hình điện thoại\nCategory: Công nghệ"), eq("Sinh viên"), eq("Rõ ràng"), eq(List.of(video)), eq(120));
        assertThat(response.referenceVideos()).hasSize(1);
        assertThat(response.referenceVideos().getFirst().videoId()).isEqualTo(7L);
        assertThat(response.estimatedDurationSeconds()).isEqualTo(45);
        assertThat(response.requestedDurationSeconds()).isEqualTo(120);
        verify(referenceVideoRepository).save(any());
    }

    @Test
    void theAiCallRunsBetweenTransactionsSoItDoesNotHoldADatabaseConnection() {
        boolean[] inTransaction = {false};
        List<String> events = new java.util.ArrayList<>();
        var tracking = new org.springframework.transaction.support.TransactionOperations() {
            @Override
            public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                inTransaction[0] = true;
                events.add("begin");
                try { return action.doInTransaction(null); }
                finally { inTransaction[0] = false; events.add("end"); }
            }
        };
        var service = new AiScriptService(List.of(aiClient), scriptRepository, referenceVideoRepository, videoRepository,
                categoryRepository, userRepository, multiProviderAi, tracking);
        ReflectionTestUtils.setField(service, "activeProvider", "mock");
        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(User.builder().email("creator@example.com").build()));
        when(aiClient.generateScript(anyString(), any(), any(), anyList(), anyInt())).thenAnswer(i -> {
            assertThat(inTransaction[0]).as("AI call must not run inside a transaction").isFalse();
            events.add("ai");
            return new GeneratedScriptDto("Title", "Audience", "Hook", "Body", "CTA", "Cues", List.of(), 30, "mock");
        });
        when(scriptRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.generateDirectScript("creator@example.com", new DirectGenerateScriptRequest(null, "Topic", "Audience", "Tone", List.of(), 30));

        assertThat(events).containsExactly("begin", "end", "ai", "begin", "end");
    }

    @Test
    void missingReferenceDoesNotGenerateOrSave() {
        when(userRepository.findByEmail("creator@example.com")).thenReturn(Optional.of(User.builder().build()));
        when(videoRepository.findAllById(List.of(99L))).thenReturn(List.of());
        assertThatThrownBy(() -> aiScriptService.generateDirectScript("creator@example.com",
                new DirectGenerateScriptRequest(null, "Chủ đề", "Audience", "Tone", List.of(99L), 60)))
                .isInstanceOf(com.tiktok.intelligence.exception.ResourceNotFoundException.class);
        verify(aiClient, never()).generateScript(any(), any(), any(), any(), anyInt());
        verifyNoInteractions(scriptRepository);
    }

    @Test
    void anotherUserCannotReadOrUpdateScript() {
        AiScript script = AiScript.builder().id(50L)
                .user(User.builder().email("user2@example.com").build()).status(ScriptStatus.DRAFT).build();
        when(scriptRepository.findById(50L)).thenReturn(Optional.of(script));
        assertThatThrownBy(() -> aiScriptService.getScriptDetail(50L, "creator@example.com"))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThatThrownBy(() -> aiScriptService.updateScriptStatus(50L, ScriptStatus.FAVORITE, "creator@example.com"))
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThat(script.getStatus()).isEqualTo(ScriptStatus.DRAFT);
        verify(scriptRepository, never()).save(any());
    }

    @Test
    void invalidProviderNeverSelectsMockFallback() {
        ReflectionTestUtils.setField(aiScriptService, "activeProvider", "invalid-provider");
        assertThatThrownBy(aiScriptService::getActiveClient)
                .isInstanceOf(com.tiktok.intelligence.exception.UpstreamServiceException.class);
        verify(aiClient, never()).supports("mock");
    }
}
