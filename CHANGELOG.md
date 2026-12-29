# Changelog

이 프로젝트의 주요 변경 사항을 기록합니다. 형식은 [Keep a Changelog](https://keepachangelog.com/ko/1.1.0/) 및 [Semantic Versioning](https://semver.org/lang/ko/)을 따릅니다.

## [1.0.0] - 2026-12-29

### Added
- PaperMC `26.3+` (Java 25) 실시간 24시간 기반 일출 동기화 기능 구현
- `sunrise-offset` 모드 및 `anchors` 구간별 선형 보간 모드 지원
- Paper `26.3+` `WorldClock#setClockRate` 기반 부드러운 태양 이동(`smooth-clock-rate`) 및 드리프트 자동 보정
- 리얼타임 토글(`/realtime on | off | toggle`, `off` 시 원래 게임룰·클락 상태 복원 및 `/time`·수면 허용)
- 일출 시각·일출 기준 틱(기본 `23100`)·타임존 실시간 변경 및 저장 명령어
- 해돋이 리허설용 `/realtime preview` 모드
- Paper 네이티브 Brigadier 명령어 등록 (`LifecycleEvents.COMMANDS`, 별칭 `/rt`) 및 인자 자동완성
- GitHub Actions CI 및 태그(`v*`) 기반 자동 릴리스 파이프라인 구축
