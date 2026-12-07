package com.transfermath.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.transfermath.entity.MockTest;
import com.transfermath.entity.MockTestAnswer;
import com.transfermath.entity.MockTestAttempt;
import com.transfermath.entity.MockTestProblem;
import com.transfermath.entity.User;
import com.transfermath.exception.MockTestTimeOverException;
import com.transfermath.exception.NotFoundException;
import com.transfermath.repository.MockTestAttemptRepository;
import com.transfermath.repository.MockTestRepository;
import com.transfermath.repository.UserRepository;
import com.transfermath.service.grading.AnswerGrader;

import lombok.RequiredArgsConstructor;

/**
 * 모의고사 응시 비즈니스 로직. (시험 시작, 제출 전 답 자동 저장, 제출과 채점, 응시 기록 조회, 시험 화면 이탈 기록)
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MockTestAttemptService {

    // 답안 최대 길이 (MOCK_TEST_ANSWERS.SUBMITTED_ANSWER 컬럼 길이)
    private static final int MAX_ANSWER_LENGTH = 200;

    private final MockTestAttemptRepository attemptRepository;
    private final MockTestRepository mockTestRepository;
    private final UserRepository userRepository;
    private final AnswerGrader answerGrader;
    private final WrongAnswerService wrongAnswerService;
    private final ObjectMapper objectMapper; // 자동 저장하는 답을 JSON 으로 바꾼다 (Spring Boot 가 만들어 둔 Bean)

    /**
     * 시험 시작: 시작 시각을 저장한다. (제한 시간은 이 시각부터 계산)
     * 이미 진행 중인 응시가 있으면 새로 만들지 않고 그 응시를 이어서 푼다.
     * (새로고침하거나 "시험 시작"을 다시 눌러서 타이머를 처음부터 다시 시작하는 것을 막기 위해)
     *
     * @return 응시 번호
     */
    @Transactional
    public Long start(Long userId, Long mockTestId) {
        MockTest mockTest = mockTestRepository.findById(mockTestId)
                .orElseThrow(() -> new NotFoundException("모의고사", mockTestId));

        Optional<MockTestAttempt> inProgress = findInProgress(userId, mockTestId);
        if (inProgress.isPresent()) {
            return inProgress.get().getId();
        }

        User user = userRepository.findById(userId).orElseThrow();
        MockTestAttempt attempt = MockTestAttempt.builder()
                .user(user)
                .mockTest(mockTest)
                .startedAt(LocalDateTime.now())
                .build();
        return attemptRepository.save(attempt).getId();
    }

    /** 한 모의고사에 대한 내 응시 기록 (최근 순) */
    public List<MockTestAttempt> findAttempts(Long userId, Long mockTestId) {
        return attemptRepository.findByUserIdAndMockTestIdOrderByIdDesc(userId, mockTestId);
    }

    /** 진행 중인 응시 (없으면 빈 Optional) */
    public Optional<MockTestAttempt> findInProgress(Long userId, Long mockTestId) {
        return findAttempts(userId, mockTestId).stream()
                .filter(MockTestAttempt::isInProgress)
                .findFirst();
    }

    /**
     * 모의고사별 내 최고 점수 (모의고사 목록 화면용).
     * @return key: 모의고사 번호, value: 최고 점수 (제출한 적 없는 모의고사는 Map 에 없음)
     */
    public Map<Long, Integer> findBestScores(Long userId) {
        Map<Long, Integer> bestScores = new HashMap<>();
        for (MockTestAttempt attempt : attemptRepository.findByUserIdAndSubmittedAtIsNotNull(userId)) {
            // merge: 처음이면 그대로 넣고, 이미 있으면 더 큰 점수로 바꾼다
            bestScores.merge(attempt.getMockTest().getId(), attempt.getScore(), Math::max);
        }
        return bestScores;
    }

    /** 모의고사의 제출된 응시 결과 (점수 높은 순, 관리자 화면용) */
    public List<MockTestAttempt> findSubmittedAttempts(Long mockTestId) {
        return attemptRepository.findByMockTestIdAndSubmittedAtIsNotNullOrderByScoreDescIdAsc(mockTestId);
    }

    /**
     * 응시 기록 1개 조회. 본인 것만 볼 수 있다.
     * @throws NotFoundException 없거나 다른 회원의 응시 기록인 경우
     */
    public MockTestAttempt findAttempt(Long attemptId, Long userId) {
        MockTestAttempt attempt = attemptRepository.findById(attemptId)
                .orElseThrow(() -> new NotFoundException("응시 기록", attemptId));

        if (!attempt.getUser().getId().equals(userId)) {
            throw new NotFoundException("응시 기록", attemptId);
        }
        return attempt;
    }

    /**
     * 답안 제출: 모든 문항을 채점해서 저장하고, 오답노트에 반영한다.
     *  - 풀지 않은 문항은 오답(0점)으로 처리한다.
     *  - 틀린 문항과 풀지 않은 문항은 오답노트에 추가하고, 맞힌 문항은 (오답노트에 있으면) 복습 완료가 된다.
     *  - 이미 제출한 응시는 다시 채점하지 않는다. (제출 버튼을 두 번 누른 경우 등)
     * 답안, 점수, 오답노트 저장은 한 트랜잭션이므로 하나라도 실패하면 모두 취소된다.
     *
     * @param answers key: 문항 ID, value: 제출한 답
     * @throws MockTestTimeOverException 제한 시간(+ 여유 시간)이 지난 경우
     */
    @Transactional
    public void submit(Long attemptId, Long userId, Map<Long, String> answers) {
        MockTestAttempt attempt = findAttempt(attemptId, userId);
        if (attempt.isSubmitted()) {
            return;
        }
        if (attempt.isExpired()) {
            throw new MockTestTimeOverException(attempt.getMockTest().getId());
        }

        MockTest mockTest = mockTestRepository.findWithProblemsById(attempt.getMockTest().getId()).orElseThrow();
        for (MockTestProblem item : mockTest.getProblems()) {
            String answer = cleanAnswer(answers.get(item.getId()));
            boolean correct = answerGrader.isCorrect(item.getProblem(), answer); // 자동 채점 (빈 답은 오답)

            attempt.addAnswer(item, answer, correct);
            wrongAnswerService.record(attempt.getUser(), item.getProblem(), correct);
        }
        attempt.submit(LocalDateTime.now()); // 점수 계산

        // 지금 바로 INSERT/UPDATE 를 실행한다 (답안은 cascade 로 INSERT, 응시 기록은 변경 감지로 UPDATE).
        // 거의 동시에 두 번 제출되면 두 번째 요청은 여기서 답안 UNIQUE 제약 오류가 난다. (Controller 에서 처리)
        attemptRepository.flush();
    }

    /**
     * 시험 화면 이탈 기록: 진행 중인 본인 응시의 이탈 횟수를 1 늘린다.
     * 시험 화면 스크립트가 다른 탭·창·프로그램으로 이동한 것을 감지할 때마다 호출한다.
     * 제출했거나 제한 시간이 지난 응시는 늘리지 않고 지금 횟수만 돌려준다.
     *
     * @return 누적 이탈 횟수
     * @throws NotFoundException 없거나 다른 회원의 응시 기록인 경우
     */
    @Transactional
    public int recordLeave(Long attemptId, Long userId) {
        MockTestAttempt attempt = findAttempt(attemptId, userId);
        if (!attempt.isInProgress()) {
            return attempt.getLeaveCount();
        }
        // UPDATE 한 번으로 DB 에서 바로 1 늘린다 (거의 동시에 온 요청도 빠짐없이 센다)
        // 제출 처리와 겹쳐도 제출 전(submitted_at 이 비어 있는) 응시만 늘어난다
        attemptRepository.increaseLeaveCount(attemptId);
        return attemptRepository.findLeaveCountById(attemptId);
    }

    /**
     * 제출 전 답 자동 저장: 시험 화면이 답을 고르거나 입력할 때마다 지금까지 입력한 답 전체를 보낸다.
     * 새로고침하거나 창을 닫았다가 다시 열어도(이어서 풀기) 입력한 답이 남는다.
     *  - 진행 중인 본인 응시만 저장한다. (제출했거나 제한 시간이 지난 응시는 저장하지 않음)
     *  - 이 모의고사의 문항이 아닌 값과 빈 답은 버리고, 답은 제출할 때와 같이 앞뒤 공백 제거·200자로 자른다.
     *
     * @param answers key: 문항 ID, value: 입력한 답
     * @return 저장했으면 true
     * @throws NotFoundException 없거나 다른 회원의 응시 기록인 경우
     */
    @Transactional
    public boolean saveDraftAnswers(Long attemptId, Long userId, Map<Long, String> answers) {
        MockTestAttempt attempt = findAttempt(attemptId, userId);
        if (!attempt.isInProgress()) {
            return false;
        }

        Map<Long, String> cleaned = new TreeMap<>(); // 문항 ID 순
        for (MockTestProblem item : attempt.getMockTest().getProblems()) {
            String answer = cleanAnswer(answers.get(item.getId()));
            if (answer != null) {
                cleaned.put(item.getId(), answer);
            }
        }
        // UPDATE 한 번으로 저장한다 (제출 처리와 겹쳐도 제출 전인 응시만 바뀐다)
        return attemptRepository.saveDraftAnswers(attemptId, toJson(cleaned)) == 1;
    }

    /**
     * 자동 저장된 답 (시험 화면을 다시 열 때 채워 넣는다).
     * @return key: 문항 ID, value: 입력한 답 (저장된 답이 없으면 빈 Map)
     */
    public Map<Long, String> findDraftAnswers(MockTestAttempt attempt) {
        if (attempt.getDraftAnswers() == null) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(attempt.getDraftAnswers(), new TypeReference<Map<Long, String>>() {
            });
        } catch (JsonProcessingException e) {
            return Map.of(); // 저장된 값을 읽을 수 없으면 빈 답으로 시작한다
        }
    }

    // 답 Map → JSON 문자열 {"31":"2","32":"1/2"}
    private String toJson(Map<Long, String> answers) {
        try {
            return objectMapper.writeValueAsString(answers);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("답을 저장할 수 없습니다.", e);
        }
    }

    /**
     * 결과 화면용: 문항별 답안.
     * @return key: 문항 ID, value: 답안
     */
    public Map<Long, MockTestAnswer> findAnswers(MockTestAttempt attempt) {
        Map<Long, MockTestAnswer> answers = new HashMap<>();
        for (MockTestAnswer answer : attempt.getAnswers()) {
            answers.put(answer.getMockTestProblem().getId(), answer);
        }
        return answers;
    }

    // 앞뒤 공백 제거. 빈 답은 null(풀지 않음), 너무 긴 답은 컬럼 길이에 맞게 자른다
    // (화면에서 200자까지만 입력되지만, 요청을 직접 조작한 경우를 대비)
    private String cleanAnswer(String answer) {
        if (answer == null || answer.isBlank()) {
            return null;
        }
        String trimmed = answer.trim();
        return trimmed.length() > MAX_ANSWER_LENGTH ? trimmed.substring(0, MAX_ANSWER_LENGTH) : trimmed;
    }
}
