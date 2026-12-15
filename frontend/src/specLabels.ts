// 사양 칸·필터의 화면 이름. 권장 사양(REQUIRED_*)과 제품 사양(CPU 등)은 코드가 달라도 같은 항목이라 이름도 같다.
// 권장 이유 설명 창은 이 이름 대신 서버의 displayName(CPU·GPU 등)을 그대로 쓴다.
export const SPEC_LABELS = {
  REQUIRED_CPU: '프로세서',
  CPU: '프로세서',
  REQUIRED_GPU: '그래픽',
  GPU: '그래픽',
  MEMORY: '메모리',
  STORAGE: '저장 공간',
  COLOR_GAMUT: '화면 색역',
  OS: '운영체제',
} as const;
