# 온라인 운영·데이터 이관

[← 프로젝트 README](../README.md)

- 아래 명령의 실행 위치: 저장소 루트

## 공식 온라인 대전

- 공식 PvP: 서버 판정 결과만 전적·랭킹에 저장
- 계정: 아이디·비밀번호 가입 및 로그인
- 기본 클라이언트: Firebase Auth·Firestore와 서울 리전 Cloud Run 서버 연결
- 기본 공개 접속값: [`online-defaults.properties`](../src/main/resources/online-defaults.properties)
- 다른 서버 연결: JAR 옆 `tetris-client.properties`에 아래 네 값 지정
- 배포 파일 제외: 비밀번호, 계정 토큰, 서버 비밀 키

```properties
online.provider=firebase
server.url=wss://YOUR_SERVICE.run.app/ws
firebase.projectId=YOUR_PROJECT
firebase.apiKey=YOUR_PUBLIC_API_KEY
```

### 이전 Render / Supabase 환경

- 수동 배포 설정: [`render.yaml`](../render.yaml); 서버 비밀 값은 Render Environment에서 관리
- DB 스키마: [`supabase/migrations`](../supabase/migrations)
- 이전 환경 접속값: `online.provider=supabase`, `server.url`, `supabase.url`, `supabase.publishableKey`
- 접수 상태·개방·중지: `RENDER_ADMIN_TOKEN`을 가진 운영자의 [`render-admin.ps1`](../scripts/render-admin.ps1)
- 이관 후: 이전 서버 접수 종료; 되돌리기 전 새 환경에서 추가된 데이터 확인
- [`install-render-keepalive.ps1`](../scripts/install-render-keepalive.ps1): 이전 Render 환경 전용 Windows 작업 스케줄러 도구; Cloud Run에서는 미사용

### Firebase + Cloud Run 이전

- Firebase Auth: 계정 관리
- Firestore: 전적·Elo·서버 실행 임대 저장
- Cloud Run Java 서버: 대전 판정·WebSocket 제공
- 서버 구현 선택: `TETRIS_BACKEND=firebase`
- 데스크톱 포함 정보: 공개 API 키만
- 서버 JAR 전용: Firebase Admin SDK·이관 도구
- 기본 접속값: 계정·전적 이관과 두 클라이언트 대전을 검증했던 환경 기준

### 실행 설정과 비용

- 필수: Cloud Run Blaze 결제 연결
- 배포 설정: **최소 0개·최대 1개, 1 vCPU/1 GiB, 인스턴스 수명 동안 CPU 할당, 요청 제한 60분**
- CPU 할당 유지: 백그라운드 임대 갱신에 필요
- Firestore 실행 임대 유지: 최대 인스턴스 설정만으로는 배포 중 중복 실행 방지 불가
- 최초 접속·순위표 조회: 일시적 503의 제한 시간 내 재시도
- 연결 후 대전 중단: 자동 재생 없음, 재접속 필요
- 비용: 실제 실행 시간·네트워크·이미지 저장량에 따라 발생 가능; 예산 알림은 지출 상한이 아님
- Render용 주기적 keepalive: Cloud Run에 연결하지 않음
- 참고: [CPU 과금 설정](https://docs.cloud.google.com/run/docs/configuring/billing-settings), [WebSocket 제한](https://docs.cloud.google.com/run/docs/triggering/websockets), [Firestore 무료 할당량](https://firebase.google.com/docs/firestore/quotas)

### 배포 전 준비

1. 전용 Firebase 프로젝트: 이메일/비밀번호 Authentication 활성화, Web 앱 등록·공개 API 키 확보
2. Firestore **Standard / Native** 기본 DB: Cloud Run과 같은 리전(기본 `asia-northeast3`)에 생성
3. Google Cloud CLI·Firebase CLI 로그인 및 승인된 결제 계정 연결
4. 규칙·인덱스 배포: `firebase deploy --only firestore --project PROJECT_ID`

- 기존 아이디 이메일 형식: `username@players.campus-quest.invalid`; 이메일 재설정 메일 사용 불가
- [`firebase/firestore.rules`](../firebase/firestore.rules): 클라이언트 직접 읽기·쓰기 모두 거부, 서버 서비스 계정의 IAM 접근만 허용
- 최초 준비의 관리자 토큰: 배포 스크립트가 Secret Manager에 무작위 생성, 기존 토큰은 교체하지 않음
- 서버 인증: 전용 `tetris-runtime` 계정의 ADC; 서비스 계정 JSON 키 미배포

```powershell
# 기본 실행은 변경 없이 배포 대상을 출력한다.
.\scripts\deploy-cloud-run.ps1 -ProjectId PROJECT_ID
# 권한·API·이미지 저장소 준비 및 검증을 포함한 이미지 빌드/배포:
.\scripts\deploy-cloud-run.ps1 -ProjectId PROJECT_ID -Provision -Deploy
```

- [`cloudbuild.yaml`](../cloudbuild.yaml)·[`Dockerfile.cloudrun`](../Dockerfile.cloudrun): JDK 21에서 Java 8 대상 빌드·전체 headless 테스트
- [`.gcloudignore`](../.gcloudignore): 로컬 인증 정보·DB 내보내기·도구 디렉터리 전송 제외
- 런타임 권한: Firestore 쓰기·Firebase Auth 조회
- 관리자 토큰: Secret Manager로 주입

## 계정·전적 이관

- 선행 조건: 비어 있는 새 프로젝트, 기존 서버 접수 중지, 진행 중 경기 정산
- 일관된 스냅샷: [`export-supabase-firebase.sql`](../scripts/export-supabase-firebase.sql)
- 내보내기 보관: **비밀번호 해시가 포함된 비공개 자료**; `.migration-private`에만 보관, 저장소·채팅·빌드 전송 금지
- `FirebaseMigration` 기본 동작: 오프라인 검증
- 명시적 적용 시 보존: UID, bcrypt 비밀번호, 전적, 경기별 평점 변경
- 재실행 범위: 같은 내보내기만 허용; 이관 중 접수 종료 유지
- 실제 적용 전: 기존 DB 백업 별도 보존

### 로컬 적용 인증

- 일반 `gcloud auth login`과 별도인 Admin SDK 인증 필요
- 임시 이관 서비스 계정의 **impersonated ADC** 사용; 일반 사용자 ADC 단독 사용 불가
- 기존 ADC 보존: 별도 운영 셸 또는 설정 디렉터리에서 진행
- 참고: [서비스 계정 가장을 통한 ADC 설정](https://docs.cloud.google.com/docs/authentication/use-service-account-impersonation#local-adc), [Firebase 로컬 인증 제약](https://firebase.google.com/docs/admin/setup#test-with-gcloud-end-user-credentials)

```powershell
$project='PROJECT_ID'
$operator='OPERATOR_GOOGLE_EMAIL'
$migrationAccount="tetris-migration@$project.iam.gserviceaccount.com"
gcloud services enable iamcredentials.googleapis.com --project=$project
gcloud iam service-accounts create tetris-migration --project=$project
gcloud projects add-iam-policy-binding $project --member="serviceAccount:$migrationAccount" --role=roles/firebaseauth.admin --condition=None
gcloud projects add-iam-policy-binding $project --member="serviceAccount:$migrationAccount" --role=roles/datastore.user --condition=None
gcloud iam service-accounts add-iam-policy-binding $migrationAccount --member="user:$operator" --role=roles/iam.serviceAccountTokenCreator --project=$project
gcloud auth application-default login --impersonate-service-account=$migrationAccount
```

```powershell
java -cp target/tetris-server.jar kr.ac.jbnu.se.tetris.migration.FirebaseMigration --input .migration-private/supabase-export.json
# 검증된 파일의 SHA-256을 사용하며, 적용용 ADC는 서버 런타임보다 높은 이관 권한이 필요하다.
$env:FIREBASE_PROJECT_ID='PROJECT_ID'
java -cp target/tetris-server.jar kr.ac.jbnu.se.tetris.migration.FirebaseMigration --input .migration-private/supabase-export.json --apply --confirm-sha256 VALIDATED_SHA256
```

- 이관·실제 로그인 검증 후: `roles/firebaseauth.admin`, `roles/datastore.user`, 운영자의 `roles/iam.serviceAccountTokenCreator` 바인딩 제거
- 서비스 계정 비공개 키 파일: 생성하지 않음
- 런타임 서비스 계정: 이관 권한 추가 금지

### 계정 동작

- 게임 ID: 최초 인증 때 UID와 영구 연결
- Firebase 공개 API의 이메일·표시 이름 변경: 게임 ID 변경 없음
- 일반 이메일 계정 접속: 이관 도구가 만든 신뢰 표시·기존 이름 기록 필요
- Firebase 로그아웃: 현재 데스크톱 메모리 세션 삭제·연결 종료; 다른 기기의 갱신 토큰까지 폐기하지 않음

## 배포 후 확인

- `/health`: 프로세스 응답
- `/ready`: 실행 임대·접수 가능 여부
- `/healthz`, `/readyz`: Render 호환 경로; Cloud Run 상태 점검에는 미사용
- 최초 접수: 닫힌 상태; `TETRIS_ADMIN_TOKEN` 설정 후 [`cloud-admin.ps1`](../scripts/cloud-admin.ps1)의 `open` 사용
- 공개 설정 전 실사용 검증: **기존 아이디 로그인 → 인터넷 2인 방 생성·참가 → 정상 종료/기권 → Elo·순위표 → 유휴 후 재접속**

```properties
online.provider=firebase
server.url=wss://YOUR_CLOUD_RUN_SERVICE.run.app/ws
firebase.projectId=YOUR_FIREBASE_PROJECT_ID
firebase.apiKey=YOUR_PUBLIC_FIREBASE_WEB_API_KEY
```

- 기존 서비스·DB: 검증 종료까지 보존
- 실경기 전적을 새 서버에 기록한 뒤 복구: 먼저 접수를 닫고 양쪽 DB 차이를 대조; 접속 주소만 되돌리면 데이터 분기

## 검증과 자료

- `-Task Test`: Java 단위·통합·로컬 WebSocket/HTTP 테스트
- `-Task NetworkFixture`: 네트워크 재생
- `-Task Preview -AllowVisibleDesktop`: 실제 GUI 확인
- 자동 검사 범위 밖: 운영 서버 배포·실제 인터넷 2인 대전
- Firebase 검사 준비: JDK 21 이상, Firebase CLI 15.33.0
- Firebase 검사 실행: `scripts/test-firebase-emulators.ps1 -JdkHome 'JDK_PATH'`
- 에뮬레이터 확인 범위: 새 `demo-` 프로젝트의 localhost에서 인증·트랜잭션·2인 WebSocket 대전·기권 저장·이관/재실행
- 비밀번호 검증 한계: CLI 에뮬레이터의 실제 bcrypt 검증 미구현; 이관 검사는 해시 바이트 보존까지 확인
- 기존 비밀번호 로그인: 실제 Firebase의 별도 테스트 계정으로 검증; 외부 Firebase 미접속 검사에서는 성공으로 표시하지 않음

