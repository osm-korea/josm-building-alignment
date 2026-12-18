# JOSM 건물 평행화

## 설치

1. JOSM의 **환경설정 → 플러그인 → 사이트 구성**에서 아래 URL을 추가합니다.

   ```text
   https://github.com/osm-korea/josm-building-alignment/releases/latest/download/josm-plugins.txt
   ```

2. **목록 다운로드**를 누르고 `buildingalignment`를 선택한 뒤 JOSM을 다시 시작합니다.

## 사용 방법

편집 레이어에서 건물 두 개 이상을 선택하고 **도구 → Align Selected Buildings**를 실행합니다. 기본 단축키는 `Ctrl+Alt+Shift+A`이며 JOSM 환경설정에서 바꿀 수 있습니다.

가장 긴 벽을 가진 건물을 기준으로 삼아 나머지 건물의 주된 벽 방향을 맞춥니다. 각 건물은 자체 중심을 기준으로 회전하므로 현재 지도 투영에서 변 길이와 각도가 보존됩니다. 다른 객체와 노드를 공유하는 건물, 멀티폴리곤의 구성원, 주된 벽 방향이 뚜렷하지 않은 윤곽은 건너뜁니다. `Ctrl+Z`로 한 번에 실행 취소할 수 있습니다.

ㄱ자 건물을 선택하고 **도구 → ㄱ자 건물을 직사각형으로 채우기** 또는 기본 단축키 `Ctrl+Alt+Shift+R`을 누르면 빈 모서리가 채워집니다. 두 바깥 벽 중 긴 쪽을 기준으로 원래 윤곽을 감싸는 직사각형을 만듭니다. 한 번에 여러 건물을 처리할 수 있으며, 태그가 달린 노드나 공유 노드를 옮기거나 제거해야 하는 경우 해당 건물은 건너뜁니다. `Ctrl+Z`로 한 번에 실행 취소할 수 있습니다.

JOSM r19678 이상과 JDK 17 이상을 대상으로 빌드합니다. `make check`는 플러그인 JAR을 만들고 설치된 JOSM API로 회전과 실행 취소를 검사합니다. JOSM JAR의 경로가 다르면 `make check JOSM_JAR=/path/to/josm.jar`로 지정합니다.

수동 설치는 `build/buildingalignment.jar`를 JOSM 사용자 데이터의 `plugins` 디렉터리에 복사하고, 고급 환경설정의 `plugins` 목록에 `buildingalignment`를 추가한 다음 JOSM을 다시 시작합니다.
