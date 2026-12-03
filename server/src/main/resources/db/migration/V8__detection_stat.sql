-- 감지 통계 익명 집계 (openapi reportDetections). 판정 개선에 동의한 기기가 하루치씩 보낸다. 서버는 더하기만 한다:
-- 기기·사용자를 묶을 수 있는 값(기기 ID, Firebase 사용자, 받은 시각, 한 번에 같이 온 앱 묶음)은 두지 않는다
CREATE TABLE detection_stat (
    package_name text NOT NULL,
    version_code bigint NOT NULL,
    signing_cert_sha256 text NOT NULL,
    -- 쓰지 않았는데 앞으로 나온 화면(액티비티) 클래스 이름
    class_name text NOT NULL,
    -- 감지 규칙 판 (예: usage-fx0-r7)
    judge_version text NOT NULL,
    -- 기기 제조사(소문자)와 안드로이드 API 수준. 제조사별 정상 화면(결제 단축 등) 오탐을 가리기 위해
    manufacturer text NOT NULL,
    sdk_int integer NOT NULL,
    -- 사용자가 폰주치의에서 이 앱을 지웠는지
    removed boolean NOT NULL,
    -- 횟수 합, 받은 줄 수(기기·날 수에 가까움), 하루 기준(3번) 이상이던 줄 수
    events bigint NOT NULL,
    reports integer NOT NULL,
    over_days integer NOT NULL,
    first_day date NOT NULL,
    last_day date NOT NULL,
    PRIMARY KEY (package_name, version_code, signing_cert_sha256, class_name, judge_version, manufacturer, sdk_int, removed)
);
