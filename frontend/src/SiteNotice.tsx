import { useEffect, useRef, useState } from 'react';
import { CloseIcon } from './ProductListView';
import './SiteNotice.css';

// 점검 공지 설정 파일. 공지를 띄우거나 끌 때는 코드가 아니라 이 파일만 고친다(docs/점검_공지_가이드.md).
// 백엔드와 다른 곳에 있어 서버 점검 중에도 읽힌다.
const NOTICE_URL = 'https://devica-site-config-prod.s3.ap-northeast-2.amazonaws.com/notice.json';

// 점검 전 공지를 닫은 사람에게는 같은 공지를 다시 띄우지 않는다. 일정이 바뀌면 다시 뜬다.
const DISMISSED_KEY = 'devica:notice-dismissed';

// 점검 전 → 점검 중 → 종료로 넘어갈 때 새로고침 없이 문구가 바뀌도록 현재 시각을 다시 잰다. 파일도 같은 주기로 다시 읽는다.
const TICK_MS = 60_000;

// message·ongoingMessage 는 선택 항목이다. 있으면 기본 문구 대신 그 문구를 그대로 보여 준다.
type Notice = { start: Date; end: Date; key: string; message: string | null; ongoingMessage: string | null };

const formatTime = new Intl.DateTimeFormat('ko-KR', {
  month: 'long',
  day: 'numeric',
  weekday: 'short',
  hour: 'numeric',
  minute: '2-digit',
  timeZone: 'Asia/Seoul',
});

function optionalText(value: unknown) {
  return typeof value === 'string' && value.trim() !== '' ? value.trim() : null;
}

// {} 는 공지를 끈다는 뜻이다. 그 밖에 형식이 틀린 내용은 고치다 만 파일일 수 있으므로 'invalid' 로 구분해 무시한다.
// 문구만 틀렸으면 기본 문구를 쓴다.
function parseNotice(raw: unknown): Notice | 'empty' | 'invalid' {
  if (typeof raw !== 'object' || raw === null || Array.isArray(raw)) {
    return 'invalid';
  }
  const { start, end, message, ongoingMessage } = raw as Record<string, unknown>;
  if (start === undefined && end === undefined) {
    return 'empty';
  }
  if (typeof start !== 'string' || typeof end !== 'string') {
    return 'invalid';
  }
  const startAt = new Date(start);
  const endAt = new Date(end);
  if (Number.isNaN(startAt.getTime()) || Number.isNaN(endAt.getTime()) || startAt >= endAt) {
    return 'invalid';
  }
  const customMessage = optionalText(message);
  const customOngoingMessage = optionalText(ongoingMessage);
  return {
    start: startAt,
    end: endAt,
    // 문구를 바꿔도 다시 띄우도록 닫은 기록의 키에 문구도 넣는다.
    key: [start, end, customMessage ?? ''].join('~'),
    message: customMessage,
    ongoingMessage: customOngoingMessage,
  };
}

function isDismissed(notice: Notice) {
  try {
    return window.localStorage.getItem(DISMISSED_KEY) === notice.key;
  } catch {
    return false;
  }
}

function rememberDismissed(notice: Notice) {
  try {
    window.localStorage.setItem(DISMISSED_KEY, notice.key);
  } catch {
    // 저장하지 못하면 다음 방문에 한 번 더 보일 뿐이다.
  }
}

// 열려 있는 탭에도 공지를 끄거나 바꾼 것이 반영되도록 파일을 1분마다 다시 읽는다.
function useNotice() {
  const [notice, setNotice] = useState<Notice | null>(null);

  useEffect(() => {
    let controller: AbortController | null = null;
    const load = () => {
      // 앞선 요청이 늦게 도착해 새 내용을 덮지 않도록 취소한다.
      controller?.abort();
      const current = new AbortController();
      controller = current;
      // 브라우저 캐시가 있어도 S3에 바뀌었는지 물어 고친 내용을 바로 받는다.
      fetch(NOTICE_URL, { signal: current.signal, cache: 'no-cache' })
        .then((response) => (response.ok ? response.json() : Promise.reject(response.status)))
        .then((raw) => {
          const parsed = parseNotice(raw);
          if (parsed !== 'invalid') {
            setNotice(parsed === 'empty' ? null : parsed);
          }
        })
        // 파일을 못 읽거나(네트워크 오류, 삭제) JSON 이 깨졌으면 마지막으로 제대로 받은 공지를 그대로 둔다.
        // 처음 열 때부터 못 읽으면 배너를 띄우지 않을 뿐 화면은 그대로 쓸 수 있다.
        .catch(() => {});
    };
    load();
    const timer = window.setInterval(load, TICK_MS);
    return () => {
      window.clearInterval(timer);
      controller?.abort();
    };
  }, []);

  return notice;
}

function useNow(enabled: boolean) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    if (!enabled) {
      return;
    }
    // 공지를 처음 받은 순간에도 지금 시각으로 판단하도록 먼저 한 번 잰다.
    setNow(Date.now());
    const timer = window.setInterval(() => setNow(Date.now()), TICK_MS);
    return () => window.clearInterval(timer);
  }, [enabled]);

  return now;
}

// 랜딩은 헤더를 히어로 위에 겹쳐 맨 위에 붙이므로(LandingPage.css), 배너가 있으면 헤더를 배너 높이만큼 내린다.
function useBannerHeight(shown: boolean) {
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    const banner = shown ? ref.current : null;
    if (banner === null) {
      return;
    }
    const root = document.documentElement;
    const observer = new ResizeObserver(() =>
      root.style.setProperty('--site-notice-height', `${banner.offsetHeight}px`),
    );
    observer.observe(banner);
    return () => {
      observer.disconnect();
      root.style.removeProperty('--site-notice-height');
    };
  }, [shown]);

  return ref;
}

export function SiteNotice() {
  const notice = useNotice();
  const now = useNow(notice !== null);
  // 닫은 공지의 키. 열린 탭에서 일정이나 문구가 바뀐 새 공지를 받으면 다시 띄운다.
  const [dismissedKey, setDismissedKey] = useState<string | null>(null);

  const active = notice !== null && now < notice.end.getTime();
  const ongoing = active && now >= notice.start.getTime();
  const shown = active && (ongoing || !(dismissedKey === notice.key || isDismissed(notice)));
  const bannerRef = useBannerHeight(shown);

  if (!shown || notice === null) {
    return null;
  }

  const dismiss = () => {
    rememberDismissed(notice);
    setDismissedKey(notice.key);
  };

  return (
    <div className="site-notice" role="status" ref={bannerRef}>
      <div className="site-notice__inner">
        <p className="site-notice__text">
          {ongoing
            ? (notice.ongoingMessage ?? (
                <>
                  <strong>서버 점검 중입니다.</strong> {formatTime.format(notice.end)}에 끝날 예정입니다.
                </>
              ))
            : (notice.message ?? (
                <>
                  <strong>서버 점검 안내</strong> {formatTime.format(notice.start)} ~ {formatTime.format(notice.end)}
                  에는 서비스를 이용할 수 없어요.
                </>
              ))}
        </p>
        {!ongoing && (
          <button className="site-notice__close" type="button" aria-label="점검 공지 닫기" onClick={dismiss}>
            <CloseIcon size={20} />
          </button>
        )}
      </div>
    </div>
  );
}
