# mc-realtime

2027년 새해 해돋이 관측을 위해 **실제 24시간 시계**와 **관리자가 지정한 일출 시각**에 맞춰 마인크래프트 월드 시간을 흐르게 하는 PaperMC 플러그인입니다.

## 지원 환경
- **PaperMC**: `26.3+` (`26.3`, `26.4`, `26.4.1` 등 `WorldClock` API 지원 버전)
- **Java**: `25+`

## 주요 기능
- **실제 24시간 기반 동기화**: `timezone`과 `sunrise-offset`(일출 시각 평행이동) 또는 `anchors`(일출·정오·일몰·자정 등 구간별 선형 보간) 모드 지원
- **부드러운 태양 이동 (`smooth-clock-rate`)**: Paper `26.3+`의 `WorldClock#setClockRate`를 사용해 클라이언트에서 프레임 단위로 해가 부드럽게 흐르도록 보간하며, 2틱 초과 오차나 `preview`/설정 변경 시 자동으로 `setFullTime` 보정
- **리얼타임 토글**: `/realtime on | off | toggle`로 언제든 켜고 끌 수 있으며 `config.yml`에 저장 (`off` 상태에서는 원래의 `ADVANCE_TIME`, `clockPaused`, `clockRate`를 복원하고 `/time` 명령어와 침대 수면을 자유롭게 허용)
- **실시간 미세 조정**: 서버 재시작 없이 일출 시각, 일출 기준 틱(기본 `23100`), 타임존 변경·저장 지원
- **리허설 프리뷰**: `/realtime preview`로 원하는 시각부터 실제 속도로 해돋이 타이밍을 사전 검증
- **네이티브 Brigadier 명령어**: Paper `LifecycleEvents.COMMANDS` 기반으로 서브커맨드와 인자 자동완성을 클라이언트에 직접 제공

## 빌드
```bash
mvn clean test package
```
산출물: `target/mc-realtime-1.0.0.jar`

## 설치
1. [GitHub Releases](https://github.com/Japsik-Server/mc-realtime/releases)에서 최신 `mc-realtime-<version>.jar`를 다운로드하거나 직접 빌드합니다.
2. `mc-realtime-<version>.jar`를 서버의 `plugins/` 폴더에 복사합니다.
3. 서버를 기동하면 `plugins/mc-realtime/config.yml`이 자동 생성됩니다.
4. 필요에 따라 `worlds`, `timezone`, `mode`, `sunrise-offset` / `anchors`를 수정한 뒤 `/realtime reload`를 실행합니다.

## 버전 관리 및 릴리스
버전은 [Semantic Versioning](https://semver.org/lang/ko/)을 따르며 `pom.xml`의 `<version>`을 단일 기준으로 사용합니다. (`plugin.yml`과 빌드 JAR 파일명에 자동 반영됩니다.)

새 버전을 릴리스할 때:
1. `pom.xml`의 `<version>`과 `CHANGELOG.md`를 업데이트하고 커밋·푸시합니다.
2. 버전과 일치하는 태그를 생성해 푸시합니다.
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```
3. GitHub Actions(`Release` 워크플로우)가 태그와 `pom.xml` 버전 일치를 검증한 뒤 테스트, 빌드, SHA-256 체크섬 생성 및 GitHub Release 발행을 자동으로 수행합니다.
   - `main` 브랜치 push / PR 시에는 `CI` 워크플로우가 테스트 및 빌드를 검증합니다.

## 명령어 (`/realtime` 또는 `/rt`)
권한: `mcrealtime.admin` (기본 `op`)

| 명령어 | 설명 |
| --- | --- |
| `/realtime` / `/realtime status` | 활성화 상태, 기준 시각, 모드, 일출 설정, 다음 일출까지 남은 시간, 월드별 `tick`/`advance`/`paused`/`rate` 확인 |
| `/realtime on` (`enable`, `resume`) | 리얼타임 동기화 활성화 및 저장 |
| `/realtime off` (`disable`, `pause`) | 리얼타임 동기화 비활성화 및 저장 (`/time` 및 침대 수면 허용) |
| `/realtime toggle` | 리얼타임 동기화 토글 |
| `/realtime preview <HH:mm:ss \| YYYY-MM-DDTHH:mm:ss \| off>` | 리허설용 가상 시각 전환 또는 실제 시각 복귀 |
| `/realtime set-sunrise <HH:mm:ss>` | 일출 시각 변경·저장·즉시 반영 (`sunrise-offset` 모드) |
| `/realtime set-sunrise-tick <0-23999>` | 일출 기준 틱 미세 조정·저장·즉시 반영 (기본 `23100`) |
| `/realtime set-timezone <ZoneId>` | 기준 시간대 변경·저장·즉시 반영 (예: `Asia/Seoul`, `UTC`, `+09:00`) |
| `/realtime reload` | `config.yml` 다시 불러오기 및 검증 |

## 설정 예시 (`config.yml`)
- `enabled: true` — 리얼타임 동기화 활성화 여부
- `timezone: "Asia/Seoul"` — IANA ZoneId 또는 UTC 오프셋
- `worlds: ["world"]` — 동기화 대상 월드 목록
- `mode: "sunrise-offset"` — `sunrise-offset` 또는 `anchors`
- `sunrise-offset.sunrise-time: "07:39:00"` — 2027-01-01 정동진/강릉 기준 (서울 `07:47:00`)
- `sunrise-offset.sunrise-tick: 23100` — 일출 기준 마인크래프트 틱
- `smooth-clock-rate: true` — Paper 26.3+ `clock rate` 기반 부드러운 태양 이동
- `pause-world-clock: false` — `WorldClock` 자체를 일시정지할지 여부
- `restore-on-disable: true` — 비활성화/종료 시 원래 게임룰 및 클락 상태 복원
- `prevent-sleep-skip: true` / `prevent-command-skip: true` — 활성화 중 수면 스킵 및 `/time` 명령 차단
