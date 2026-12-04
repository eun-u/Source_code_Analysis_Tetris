<div align="center">
  <img src="src/main/resources/ui/campus-rpg/tetris-monster-logo.png" alt="Tetris Monster RPG 로고" width="310">
  <h1>Campus Quest Tetris</h1>
  <p>블록을 쌓고, 몬스터를 물리치고, 캠퍼스를 돌파하는 퍼즐 RPG</p>
  <p><code>Java 8+</code> · <code>Swing</code> · <code>Maven</code> · <code>WebSocket PvP</code></p>
</div>

## 게임 구성

| 모드 | 플레이 |
| :-- | :-- |
| **스토리** | 대학교 → 졸업 → 취업, 3개 과정·9개 전투 |
| **로컬** | 혼자 즐기는 테트리스 플레이 |
| **온라인 PvP** | 서버 판정 2인 대전, 전적·Elo·순위표 |

- 전투 요소: 몬스터 AI, 아이템, HOLD, FEVER, HP·가비지 공격
- 설정 메뉴: 음량, 조작 튜토리얼, 온라인 계정
- 진행·설정 저장 위치: 사용자 홈 디렉터리의 `.tetris-monster`

### 스토리의 9개 상대

| 대학교 | 졸업 | 취업 |
| :-- | :-- | :-- |
| 술 → 교양 → 교수 | 재수강 F → GPT → 캡스톤 | 코딩 테스트 → 면접관 → 기업 |

## 시작하기

- 준비물: **JDK 8 이상**, PowerShell, 인터넷 연결(최초 Maven 의존성 다운로드 및 온라인 대전 시)
- 실행 위치: 저장소 루트
- JDK 선택: `JAVA_HOME` 또는 `-JdkHome 'JDK_경로'`

```powershell
.\build.ps1 -Task Test
.\build.ps1 -Task Run
```

- `-Task Test`: 전체 headless 테스트·클라이언트 및 서버 JAR 빌드
- `-Task Run`: 빌드 후 데스크톱 게임 실행
- 빌드 결과: `out/tetris.jar`, `out/tetris-server.jar`
- 빌드된 게임만 재실행: `java -jar out/tetris.jar`

### 조작

| 키 | 동작 |
| :-- | :-- |
| `←` / `→` | 좌우 이동 |
| `↑` / `↓` | 회전 |
| `D` / `Space` | 한 칸 낙하 / 즉시 낙하 |
| `C` | HOLD |
| `1`–`4` | 아이템 슬롯 사용 |
| `P` / `Esc` | 로컬 일시정지 / 이전 화면 |

## 프로젝트 구조

| 위치 | 역할 |
| :-- | :-- |
| [`app`](src/main/java/kr/ac/jbnu/se/tetris/app) · [`ui/seongeun`](src/main/java/kr/ac/jbnu/se/tetris/ui/seongeun) | 화면 전환·입력·전투 UI |
| [`core`](src/main/java/kr/ac/jbnu/se/tetris/core) · [`battle`](src/main/java/kr/ac/jbnu/se/tetris/battle) · [`item`](src/main/java/kr/ac/jbnu/se/tetris/item) | 블록·전투·아이템 규칙 |
| [`story`](src/main/java/kr/ac/jbnu/se/tetris/story) · [`ai`](src/main/java/kr/ac/jbnu/se/tetris/ai) | 캠페인 진행·몬스터 행동 |
| [`network`](src/main/java/kr/ac/jbnu/se/tetris/network) · [`ranking`](src/main/java/kr/ac/jbnu/se/tetris/ranking) | 대전 통신·서버 판정·전적 |
| [`src/main/resources`](src/main/resources) | 난이도·전투 밸런스·AI 설정, 이미지·오디오 |

- 전투별 난이도: [`stages.properties`](src/main/resources/story/stages.properties) — HP, 낙하 속도, 몬스터 간격·아이템 레벨 등
- 공통 전투 공식: [`balance.properties`](src/main/resources/battle/balance.properties)
- AI 평가 가중치: [`profiles.properties`](src/main/resources/ai/profiles.properties)
- 설정 변경 후 검증: `.\build.ps1 -Task Test`

## 온라인 대전과 검증

- 기본 연결: Firebase Authentication·Firestore, Cloud Run의 Java WebSocket 서버
- 전적·랭킹 반영 기준: 서버에서 확정한 공식 대전 결과
- 다른 서버 설정: JAR 옆 `tetris-client.properties`에 공개 접속값 지정
- 비밀 정보: 비밀번호·계정 토큰·서버 비밀 키의 배포 파일 포함 금지
- 운영·배포·데이터 이관 절차: [운영 가이드](docs/OPERATIONS.md)

```properties
online.provider=firebase
server.url=wss://YOUR_SERVICE.run.app/ws
firebase.projectId=YOUR_PROJECT
firebase.apiKey=YOUR_PUBLIC_API_KEY
```

| 확인 작업 | 명령 또는 범위 |
| :-- | :-- |
| 전체 자동 검사 | `.\build.ps1 -Task Test` — Java 단위·통합·로컬 WebSocket/HTTP |
| 네트워크 재생 | `.\build.ps1 -Task NetworkFixture` |
| 수동 화면 확인 | `.\build.ps1 -Task Preview -AllowVisibleDesktop` |
| Firebase 에뮬레이터 | `scripts/test-firebase-emulators.ps1 -JdkHome 'JDK_경로'` — JDK 21 이상·Firebase CLI 필요 |

- 자동 검사 범위 밖: 운영 서버 배포 상태·실제 인터넷 2인 대전
- Firebase 에뮬레이터 범위 밖: 이관 계정의 실제 비밀번호 로그인 — 별도 Firebase 테스트 계정으로 확인

## 리소스 출처

- 효과음: Kenney [UI Audio](https://kenney.nl/assets/ui-audio), [Impact Sounds](https://kenney.nl/assets/impact-sounds), [Digital Audio](https://kenney.nl/assets/digital-audio) (CC0, 게임용 WAV로 변환)
- 일부 배경음·이미지: 팀의 `University_Simulation` 프로젝트 (`audio/university`, `ui/university`)
- 신규 게임 이미지: `ui/campus-rpg`, `ui/puzzle-rpg`, `ui/characters`
- 포함 글꼴의 조건: [`OFL.txt`](src/main/resources/ui/fonts/OFL.txt), [`Jalnan-LICENSE.pdf`](src/main/resources/ui/fonts/Jalnan-LICENSE.pdf)
- 상세 원본 해시·제작 기록: 제출용 소스 저장소 외부에 별도 보관
