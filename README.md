# 🛒 Event-Driven Group Purchase MSA

Apache Kafka와 Spring Boot 기반의 이벤트 주도 공동구매 시스템입니다.

## Backend MVP

현재 범위는 **목표 달성형 공동구매 + 모의 결제 + 비동기 구매 조회**입니다.
실제 인증·PG 결제·자동 만료/미성사 보상·외부 운영 배포는 포함하지 않습니다.
이번 MVP 보강은 사용자 요청으로 **빌드·실행·회귀 테스트를 수행하지 않았습니다.**
아래 기존 날짜별 검증 결과는 이전 커밋에서 수행한 기록이며 이번 변경의 검증을 뜻하지 않습니다.

### 한 번에 실행

```powershell
docker compose -f compose.mvp.yml up --build -d
docker compose -f compose.mvp.yml ps
docker compose -f compose.mvp.yml logs --tail=100 groupbuy-service inventory-service
```

Docker가 설치되어 있어야 합니다. 이미지 빌드에는 의존성 다운로드가 필요하며 테스트는 제외합니다.
기존 `docker-compose.yml`의 개발용 DB·브로커와 다른 `groupbuy-mvp` 프로젝트/볼륨을 사용합니다.
기존 로컬 앱이 8081/8082를 사용한다면 먼저 중지하세요. 기존 DB를 삭제하거나 임의 baseline하지 않습니다.

| 구성 | MVP 주소 |
| --- | --- |
| groupbuy API | `http://localhost:8081` |
| inventory 상태 API | `http://localhost:8082` |
| Kafka UI | `http://localhost:18989` |
| Kafka 외부 접속 | `localhost:19094` |
| groupbuy / inventory DB | `localhost:15433` / `localhost:15434` |

앱과 DB는 준비 상태 확인 후 기동합니다. `/ops/health`는 앱/DB 접속 확인용이며 Kafka 또는 전체 구매
흐름의 정상 동작까지 보증하지 않습니다. 종료는 `docker compose -f compose.mvp.yml down`으로 하며
볼륨은 유지합니다. `down -v`는 데이터를 삭제하므로 초기화가 필요하다고 명확히 판단한 경우에만 사용하세요.

두 Compose 구성 모두 Kafka의 `KAFKA_LOG_DIRS`를 `/var/lib/kafka/data`로 명시해 실제 메시지
저장 경로와 `kafka_data` 볼륨 경로를 일치시킵니다. 기존 컨테이너가 다른 경로에 저장한 데이터는
설정 변경만으로 이관되지 않습니다. 보존할 메시지가 있다면 컨테이너 제거·재생성 전에 이관해야 합니다.

### 구매 흐름과 응답 계약

[mvp-requests.http](mvp-requests.http)를 위에서부터 실행하세요. 시작/종료 시각을 실행 시점에 맞춰
수정해야 하며 Compose 앱의 시간대는 `Asia/Seoul`입니다. 로컬 JAR 실행 시에도 같은 시간대를 사용하세요.

1. `POST /products`: 응답의 실제 `productId`를 사용합니다. 요청의 임의 productId로 상품을 찾지 않습니다.
2. `POST /groupbuy`: **201 JSON**으로 `groupbuyId`와 상태를 반환합니다.
3. `POST /groupbuy/{id}/open`: JSON으로 최신 상태를 반환합니다.
4. `POST /groupbuy/{id}/participate`: **202 JSON**과 `Location` 헤더로 참여 ID를 반환합니다.
5. `GET /participations/{id}` 또는 `GET /participations/{id}/purchase`를 반복 조회합니다.

기존 문자열 생성/오픈/참여 응답을 JSON으로 변경했으므로 이를 파싱하던 클라이언트는 수정해야 합니다.
참여 응답은 접수 결과이며 결제 완료가 아닙니다. 구매 조회의 `order`/`payment`가 null이면 아직
생성되지 않은 상태입니다. REQUESTED라면 기다려 다시 조회하고, FAILED와 주문 없음은 차감 실패일 수 있습니다.
구매 조회는 groupbuy 서비스 자신의 DB에서 읽기 전용 스냅샷을 조합하며 inventory DB를 직접 읽지 않습니다.

- `user-ok`: 모의 결제 성공 → 주문 `PAID`.
- `user-fail`: 모의 결제 실패 → 주문 `CANCELLED`, 참여 `FAILED`, 비동기 재고 복구.
- 재고 부족: 참여 `FAILED`, 주문/결제 미생성.
- 주문 취소 상태만으로 재고 복구 완료를 뜻하지 않습니다. inventory의 `/ops/inventory/{productId}`에서 확인합니다.

### MVP 정합성 및 운영 확인

결제 생성은 주문 ID 유일성 제약과 원자적 INSERT로 중복을 무시하며, 같은 주문은 행 잠금 후 최초
결제 결과를 재발행합니다. 주문 상태는 `CREATED → PAID/CANCELLED`만 허용하고 완료 상태를 뒤집지 않습니다.
지연된 재고 실패 이벤트는 SUCCESS 참여를 덮어쓰지 않으며 실제 주문 취소 보상만 SUCCESS를 FAILED로 바꿉니다.

양쪽 서비스의 `GET /ops/summary`에서 `pending_outbox`, `published_outbox`, `failed_events` 개수를 봅니다.
이력 상세와 Kafka lag는 아래 Compose 명령 및 Kafka UI로 확인할 수 있습니다.

```powershell
docker compose -f compose.mvp.yml exec groupbuy-db psql -U groupbuy -d groupbuy -c "SELECT outbox_id,topic,attempts,next_attempt_at,last_error FROM tb_outbox_event WHERE status='PENDING' ORDER BY created_at LIMIT 20;"
docker compose -f compose.mvp.yml exec inventory-db psql -U inventory -d inventory -c "SELECT topic,error_message,created_at FROM tb_failed_event ORDER BY created_at DESC LIMIT 20;"
```

이 구성은 인증 없는 로컬 개발용이며 포트는 loopback에만 노출합니다. 외부 운영망에 공개하지 마세요.
공동구매 생성 시 상품 존재 여부를 확인하고, 시작 전/마감 후 신규 접수를 차단합니다. 단, 마감 전
접수된 참여는 처리 완료 시각과 무관하게 기존 정책대로 확정할 수 있습니다.
**목표 미달 자동 종료·예약 재고 해제는 제외**되어, 미달 참여의 예약 재고가 남을 수 있습니다.
따라서 자동 만료를 포함한 일반 상용 공동구매 기능 전체가 완성됐다는 의미는 아닙니다.

후속 검증·고도화·학습 계획은 [MVP 이후 고도화 학습 목록](docs/MVP이후_고도화_학습목록.txt)에 정리했습니다.

공동구매 참여, 재고 차감, 주문 생성, 결제와 취소 보상을 비동기 이벤트로 연결합니다. 서비스별 데이터베이스를 분리하고 Choreography Saga 방식으로 서비스 간 결합도를 낮추면서 최종적 일관성을 관리하는 학습 프로젝트입니다.

## System Architecture

```text
                         HTTP API
                            |
                            v
                  +--------------------+
                  |  groupbuy-service  |
                  |  Java / Spring     |
                  +---------+----------+
                            |
                            | publish / consume
                            v
                  +--------------------+
                  |    Apache Kafka    |
                  |    KRaft mode      |
                  +---------+----------+
                            |
                            | publish / consume
                            v
                  +--------------------+
                  | inventory-service  |
                  | Kotlin / Spring    |
                  +--------------------+

          groupbuy-service             inventory-service
                  |                            |
                  v                            v
       PostgreSQL :5433             PostgreSQL :5434
```

### 공동구매 참여와 재고 차감

```mermaid
sequenceDiagram
    autonumber
    actor User as 사용자
    participant GB as groupbuy-service
    participant Kafka
    participant IV as inventory-service

    User->>GB: POST /groupbuy/{id}/participate
    Note over GB: Participation = REQUESTED
    GB->>Kafka: groupbuy.participation.requested
    Kafka-->>IV: ParticipationRequestedEvent

    alt 재고 차감 성공
        IV->>IV: 재고 차감
        IV->>Kafka: inventory.stock.decreased
        Kafka-->>GB: StockDecreasedEvent
        Note over GB: Participation = SUCCESS
    else 재고 부족 등 비즈니스 실패
        IV->>Kafka: inventory.stock.decrease-failed
        Kafka-->>GB: StockDecreaseFailedEvent
        Note over GB: Participation = FAILED
    end
```

### 주문, 결제와 보상 흐름

1. 공동구매 목표 수량이 달성되면 `groupbuy.confirmed` 이벤트가 발행됩니다.
2. 참여 성공 건을 기준으로 주문을 생성하고 `order.created` 이벤트를 발행합니다.
3. 결제 결과는 `payment.completed` 이벤트로 주문 상태에 반영됩니다.
4. 주문 취소 시 `order.cancelled` 이벤트를 발행하고 inventory-service가 재고를 복구합니다.

목표 수량은 성사 기준입니다. 목표 달성 후 신규 참여 요청은 차단하지만, 달성 전에
접수된 참여는 재고 결과가 늦게 도착해도 확정합니다. 추가 확정 시 같은
`groupbuy.confirmed` 이벤트를 발행하고 아직 주문이 없는 성공 참여만 주문으로 만듭니다.
참여 확정은 참여 행 잠금, 주문 생성은 공동구매 행 잠금과 참여 ID 유일성 제약으로
중복 반영을 방지합니다. 기존 주문이 취소된 참여도 다시 주문하지 않습니다.

V6 마이그레이션은 기존 중복 주문이 있으면 중단하며 데이터를 자동 삭제하지 않습니다.
2026-11-11 별도 검증 DB에서 Flyway/JPA validate와 실제 Kafka/HTTP 흐름을 확인했습니다.
목표 1에 선접수한 2건 모두 주문·결제로 이어지고, 확정 이벤트 반복 전달에도 주문과
결제는 각 2건을 유지했습니다. 이 종단 검증은 재고 복구 멱등성 변경도 함께 적용한 상태에서 수행했습니다. 실제 병렬 실행을 통한 동시성 검증은 미실시입니다.

## Reliability

### groupbuy Transactional Outbox

groupbuy-service는 도메인 트랜잭션의 커밋 전에 발행할 이벤트를 `tb_outbox_event`에
함께 저장합니다. 직렬화나 Outbox 저장이 실패하면 도메인 변경도 롤백합니다.
스케줄러가 `PENDING` 이벤트를 한 건씩 `FOR UPDATE SKIP LOCKED`로 잠그고,
Kafka 성공 응답을 받은 후 `PUBLISHED`로 변경합니다. 앱 인스턴스가 여러 개여도
각 발행기는 다른 발행기가 잠근 행을 건너뜁니다.

폴링 간격은 기본 1초, 한 회차 최대 20건이며 각각 별도 트랜잭션입니다.
전송 중에는 DB 연결과 행 잠금을 유지합니다. 프로듀서의 메타데이터 대기는 최대 5초,
발행 결과 Future 대기는 최대 12초로 제한합니다. 실패한 이벤트는 오류와 시도 횟수를
저장하고 2초부터 최대 60초 간격으로 계속 재시도합니다. 최종 실패로 자동 폐기하지 않습니다.
`outbox.publisher.enabled=false`로 발행기만 중지할 수 있습니다.

이번 적용 범위는 groupbuy의 상품 생성, 참여 요청, 공동구매 확정, 주문 생성,
결제 완료, 주문 취소 이벤트입니다. inventory의 결과 발행은 아래의 별도 Outbox를 사용합니다.
발행 완료 기록은 자동 삭제하지 않으며 보존/정리 정책과 적체 모니터링은 후속 과제입니다.

Kafka 전송 성공 후 DB 완료 기록 전에 장애가 발생하면 중복 발행될 수 있으므로
소비 멱등성이 필요합니다. 다중 발행기와 실패 재시도로 동일 키의 발행 순서도 바뀔 수 있습니다.
도입 전에 이미 유실된 이벤트는 자동 복구하지 않습니다.

2026-11-12 검증 DB의 V6 → V7 및 JPA validate, Outbox 저장 실패 시 상품 롤백,
잘못된 프로듀서 주소에서 미발행 보존과 재시작 후 복구를 확인했습니다.
복구한 1건과 앱 두 개가 함께 처리한 30건을 합쳐 이벤트 31건이 모두 발행됐고,
발행 로그 중복 ID는 0건이며 Kafka 토픽 오프셋 증가량도 31건이었습니다. 검증은 상품 생성 이벤트 중심이며
전송 성공과 DB 커밋 사이의 프로세스 장애 주입은 미실시입니다.

### inventory Transactional Outbox

inventory-service는 Flyway V6의 `tb_outbox_event`를 서비스 전용 DB에 생성합니다.
참여 요청 처리 시 재고 차감, 차감 성공·실패 결과, 결과 이벤트 Outbox를 같은 트랜잭션으로
저장합니다. 직렬화나 Outbox 저장에 실패하면 재고와 차감 이력도 롤백됩니다.
리스너는 Kafka에 직접 결과를 전송하지 않으며, 발행기는 groupbuy와 같은 폴링·행 잠금·
응답 확인·실패 지연 재시도 방식을 사용합니다. 새 공용 라이브러리나 서비스 간 DB 참조는 없습니다.

기존 정책대로 중복 참여 요청도 최초 결과를 재발행합니다. 요청마다 새 Outbox 행을 만들되
payload의 결과 eventId·시각·상품·수량은 최초 저장값을 유지합니다. 따라서 같은 eventId가
여러 Outbox 행에 있을 수 있으며, Outbox ID와 도메인 이벤트 ID는 구분됩니다.
내용 불일치 시 WARN 로그를 남기며, 재고 보충 후에도 최초 실패 결과는 바뀌지 않습니다.

2026-12-03 검증 DB의 V5 → V6와 JPA validate, 결과 발행 불가 시 PENDING 보존,
재시작 후 복구, Outbox 저장 실패 시 차감 롤백 및 재처리 성공을 확인했습니다.
복구 5건과 두 인스턴스가 처리한 추가 32건을 합친 37건이 모두 발행됐으며,
발행 로그는 A 17건/B 20건, 중복 Outbox ID는 0건이었습니다. Kafka 결과 토픽 증가량도
성공 34건·실패 3건으로 일치했고, 중복 요청의 결과 JSON도 동일함을 직접 소비해 확인했습니다.

이번 검증은 inventory 경로 중심이며 전체 구매 종단 회귀와 전송 성공 직후의 프로세스
강제 종료는 미실시입니다. 중복 발행·순서 변경 가능성, 이력 보존 및 적체 모니터링 과제는
groupbuy Outbox와 같습니다. 도입 전 차감 결과를 자동으로 Outbox에 보충하지는 않습니다.
공통 Kafka 발행 장애는 Retry/DLT 토픽 전송에도 영향을 줄 수 있어 별도 운영 대응이 필요합니다.

### Non-blocking Retry와 DLT

Kafka 리스너는 `@RetryableTopic`을 사용합니다. 시스템 예외가 발생하면 소비자 스레드에서 대기하지 않고 Retry 토픽으로 메시지를 이동시킨 후, 재시도를 모두 소모한 메시지를 DLT로 보냅니다.

```text
original topic
  → retry-1000
  → retry-2000
  → dlt
```

groupbuy-service와 inventory-service는 최종 실패 이벤트를 각 서비스의 `tb_failed_event`에 저장합니다.

| 컬럼 | 내용 |
| --- | --- |
| `topic` | 최초 원본 Kafka 토픽 |
| `original_partition` | 원본 Kafka 레코드의 파티션 (헤더 누락 시 NULL) |
| `original_offset` | 원본 Kafka 레코드의 오프셋 (헤더 누락 시 NULL) |
| `payload` | 재처리에 필요한 원본 이벤트 JSON |
| `error_message` | 마지막 처리 실패 메시지 |
| `created_at` | 실패 기록 시각 |

groupbuy-service와 inventory-service는 `(topic, original_partition, original_offset)` 복합 유일성 제약과 원자적인 중복 무시 INSERT를 사용합니다. 원본 좌표가 모두 있는 경우 동일한 원본 Kafka 레코드의 DLT 이벤트가 재전달되어도 한 번만 기록합니다.

원본 `partition` 또는 `offset` 헤더가 누락된 경우에도 실패 기록은 저장하며, 중복 방지를 보장할 수 없다는 WARN 로그를 남깁니다. 이 경우 재전달 시 중복 기록이 생길 수 있습니다. 기존 실패 기록의 원본 좌표는 NULL로 유지하며, 이번 변경으로 기존 중복 기록을 정리하지는 않습니다.

> Non-blocking Retry는 처리량을 보호하지만 동일 키 이벤트의 처리 순서가 달라질 수 있습니다. 도메인 상태 전이와 멱등성 보강은 지속적인 개선 대상입니다.

### 주문 취소 재고 복구 멱등성

inventory-service는 `stock_restore_history.order_id` PK와 충돌 무시 INSERT를 사용해
같은 주문의 재고 복구를 한 번만 반영합니다. 복구 기록과 재고 증가는 하나의 DB
트랜잭션에서 커밋하며, 재고 처리 실패 시 기록도 롤백합니다. 수량은 양수만 허용합니다.

같은 주문이 다른 eventId나 Kafka 좌표로 다시 전달되어도 재고를 추가로 늘리지 않습니다.
상품 또는 수량이 기존 복구 이력과 다르면 최초 결과를 유지하고, 저장된 값과 수신 값을
WARN 로그에 남깁니다. 실제 DB 오류는 기존 Retry/DLT 경로로 전달합니다.

주문당 전체 취소 한 번을 전제로 하며 부분 취소는 지원하지 않습니다. 도입 전에 이미
복구된 주문은 이력이 없으므로 과거 이벤트 재전달을 보호하지 못합니다. 복구 이력을
삭제하면 해당 주문의 중복 방지도 사라집니다. 실제 차감 여부 확인, 차감 멱등성과
DB 변경 후 Kafka 발행 실패는 별도 개선 대상입니다.

검증 현황(2026-11-11): JDK 21 빌드, 별도 DB의 Flyway/JPA validate,
실제 Kafka 순차 중복 및 내용 불일치, 결제 실패 복구, 없는 상품 처리 시 이력 롤백,
0/음수 수량 거부와 Retry/DLT, 상품 생성 후 동일 주문 재전달을 확인했습니다.
실제 병렬 실행을 통한 동시성 검증은 미실시입니다.

### 참여 재고 차감 멱등성

inventory-service는 Flyway V5의 `stock_deduction_history.participation_id` PK와
충돌 무시 INSERT로 동일 참여의 재고 차감을 한 번만 반영합니다. 이력 생성, 재고 행 잠금,
차감과 결과 확정은 같은 DB 트랜잭션에서 처리합니다. 상품 미등록이나 DB 오류가 발생하면
이력도 롤백되어 기존 Retry/DLT 경로로 전달됩니다.

재고 부족과 0/음수 수량은 최종 실패 결과로 저장합니다. 실패 후 재고를 보충해도 같은
참여 ID는 실패 결과를 재발행하며, 다시 구매하려면 새 참여 요청이 필요합니다.
같은 참여 ID의 상품·수량·공동구매·사용자가 달라지면 WARN 로그를 남기고 최초 저장한
상품·수량·결과 이벤트 ID·시각으로 결과를 재발행합니다. 입력 이벤트 ID나 Kafka 좌표가
바뀌어도 동일한 참여로 취급하며, 빈 참여 ID는 정상 처리하지 않습니다.

2026-11-12 검증 DB의 V4 → V5 업그레이드, JPA validate, 실제 Kafka 순차 중복 전달,
내용 불일치, 재고 보충 후 실패 유지, 새 참여 성공, 상품 미등록 시 이력 롤백 및
상품 생성 후 재전달 성공을 확인했습니다. 결과 이벤트의 ID·시각·원본 내용 유지도 확인했습니다.
실제 병렬 처리와 프로세스 장애 주입 검증은 미실시입니다.

도입 이전 차감은 이력이 없으므로 과거 요청 재전달을 보호하지 못합니다. 이력 삭제 시
중복 방지 근거도 사라집니다. 현재 결과 저장 후 Kafka 발행은 inventory Outbox로 복구합니다.
단, Outbox 도입 이전의 미발행 결과는 자동 보충하지 않습니다.

### Schema Management

- groupbuy-service와 inventory-service는 Flyway 마이그레이션과 `ddl-auto=validate`를 사용합니다.
- 서비스별 PostgreSQL 데이터베이스를 독립적으로 사용하며 다른 서비스의 테이블이나 Repository를 직접 참조하지 않습니다.
- Kafka payload는 Jackson 3 기반 message converter를 통해 이벤트 DTO로 바인딩됩니다.

## Tech Stack

| 분류 | 기술 |
| --- | --- |
| Runtime | Java 21 |
| Framework | Spring Boot 4.0.6 |
| Languages | Java, Kotlin 2.1 |
| Data | Spring Data JPA, PostgreSQL 16, Flyway |
| Messaging | Apache Kafka (KRaft), Spring Kafka |
| Serialization | Jackson 3 (`tools.jackson.*`) |
| Infrastructure | Docker, Docker Compose, Kafka UI |

## Services

### [groupbuy-service](services/groupbuy-service)

Java 기반 핵심 서비스입니다.

- 상품 등록과 조회
- 공동구매 생성·오픈과 상태·수량 조회
- 참여 요청 검증과 상태 관리 (잘못된 입력은 HTTP 400)
- 주문 생성, 결제 결과 반영과 취소
- Kafka Retry/DLT 및 최종 실패 이벤트 대사

주요 HTTP API:

| Method | Path | 설명 |
| --- | --- | --- |
| `POST` | `/products` | 상품 등록 |
| `GET` | `/products` | 상품 목록 조회 |
| `GET` | `/products/{productId}` | 상품 단건 조회 |
| `POST` | `/groupbuy` | 공동구매 생성 |
| `GET` | `/groupbuy/{groupbuyId}` | 공동구매 상태·목표 수량·현재 확정 수량 조회 |
| `POST` | `/groupbuy/{groupbuyId}/open` | 공동구매 오픈 |
| `POST` | `/groupbuy/{groupbuyId}/participate` | 공동구매 참여 요청 |

### [inventory-service](services/inventory-service)

Kotlin 기반 재고 서비스입니다.

- 상품 생성 이벤트를 통한 재고 등록
- 참여 요청 이벤트를 통한 재고 차감
- 재고 차감 성공·실패 이벤트 발행
- 주문 ID 기반 멱등성을 보장하는 주문 취소 재고 복구
- Kafka Retry/DLT 및 원본 레코드 좌표 기반 실패 이벤트 중복 방지

### Skeleton Services

- [product-service](services/product-service)
- [user-service](services/user-service)

향후 상품과 사용자 도메인을 별도 서비스로 분리하기 위한 애플리케이션 스켈레톤입니다.

## Run Locally

### Prerequisites

- JDK 21
- Docker 및 Docker Compose

### 1. Infrastructure

```bash
docker compose up -d
```

| Component | Address |
| --- | --- |
| Kafka external listener | `localhost:9094` |
| Kafka UI | [http://localhost:8989](http://localhost:8989) |
| groupbuy PostgreSQL | `localhost:5433` |
| inventory PostgreSQL | `localhost:5434` |

### 2. Applications

macOS/Linux:

```bash
cd services/groupbuy-service
./gradlew bootRun

cd ../inventory-service
./gradlew bootRun
```

Windows PowerShell:

```powershell
cd services/groupbuy-service
.\gradlew.bat bootRun

cd ..\inventory-service
.\gradlew.bat bootRun
```

| Service | Port |
| --- | --- |
| groupbuy-service | `8081` |
| inventory-service | `8082` |

## Main Kafka Topics

| Topic | Producer | Consumer | 목적 |
| --- | --- | --- | --- |
| `product.created` | groupbuy-service | inventory-service | 재고 초기화 |
| `groupbuy.participation.requested` | groupbuy-service | inventory-service | 재고 차감 요청 |
| `inventory.stock.decreased` | inventory-service | groupbuy-service | 참여 확정 |
| `inventory.stock.decrease-failed` | inventory-service | groupbuy-service | 참여 실패 |
| `groupbuy.confirmed` | groupbuy-service | groupbuy-service | 미주문 성공 참여의 주문 생성·추가 생성 |
| `order.created` | groupbuy-service | groupbuy-service | 결제 생성 |
| `payment.completed` | groupbuy-service | groupbuy-service | 주문 완료·취소 |
| `order.cancelled` | groupbuy-service | inventory-service, groupbuy-service | 재고 복구와 참여 실패 처리 |

## Roadmap

- Outbox 전송 성공과 DB 완료 기록 사이의 프로세스 장애 주입 검증
- Outbox 적체 모니터링과 발행 완료 이력 보존/정리 정책
- 이벤트 ID 기반 소비 멱등성 보장
- Retry/DLT lag 및 실패 이벤트 운영 모니터링
- 안전한 DLT Replay 절차와 복구 상태 관리
- malformed JSON처럼 DTO 변환 단계에서 실패한 메시지의 원문 보존
- API Gateway와 서비스 디스커버리 검토
