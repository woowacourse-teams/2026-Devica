import { useEffect, useRef, useState } from 'react';
import { usePathname, useSearch } from 'wouter/use-browser-location';
import { track } from './analytics';
import { CloseIcon, MenuIcon } from './icons';
import { DESKTOP_MEDIA, go, navigateInside, PATHS } from './routes';
import { ServiceEntryLink } from './ServiceEntryLink';
import { useLogoIntro } from './useLogoIntro';
import './SiteLayout.css';

const LOGO_LETTERS = [...'DEVICA'];

type Props = {
  onGuide: () => void;
  onProductList: () => void;
  boardHref: string;
  onBoard: () => void;
  boardActive: boolean;
  productListActive: boolean;
  guideActive: boolean;
};

export function SiteHeader({
  onGuide,
  onProductList,
  boardHref,
  onBoard,
  boardActive,
  productListActive,
  guideActive,
}: Props) {
  const pathname = usePathname();
  const search = useSearch();
  const menuButton = useRef<HTMLButtonElement>(null);
  const logoRef = useRef<HTMLAnchorElement>(null);
  useLogoIntro(logoRef, pathname === PATHS.home);
  const [menuOpen, setMenuOpen] = useState(false);

  // biome-ignore lint/correctness/useExhaustiveDependencies: 화면이 바뀌면 메뉴를 닫는다.
  useEffect(() => {
    setMenuOpen(false);
  }, [pathname, search]);

  useEffect(() => {
    if (!menuOpen) return;
    const close = () => setMenuOpen(false);
    const closeOnEscape = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        close();
        menuButton.current?.focus();
      }
    };
    const closeOnDesktop = () => {
      if (window.matchMedia(DESKTOP_MEDIA).matches) close();
    };
    const covered = document.querySelectorAll<HTMLElement>('#main-content, .site-footer');
    for (const element of covered) element.inert = true;
    document.body.style.overflow = 'hidden';
    document.addEventListener('keydown', closeOnEscape);
    window.addEventListener('resize', closeOnDesktop);
    return () => {
      for (const element of covered) element.inert = false;
      document.body.style.overflow = '';
      document.removeEventListener('keydown', closeOnEscape);
      window.removeEventListener('resize', closeOnDesktop);
    };
  }, [menuOpen]);

  // 해시 링크(#main-content)로 옮기면 방문 기록에 새 칸이 쌓이고, 그 칸의 state 가 비어 뒤로 가기에 쓰는 from 등을 잃는다.
  // 그래서 기록은 그대로 두고 본문에 초점만 옮긴다.
  function skipToMain() {
    document.getElementById('main-content')?.focus();
  }

  function toggleMenu() {
    if (!menuOpen && !boardActive) {
      track('board_entry_viewed', {});
    }
    setMenuOpen(!menuOpen);
  }

  return (
    <header className="site-header" data-menu-open={menuOpen}>
      {/* 키보드 사용자가 메뉴를 건너 본문으로 바로 간다. 본문(main)은 tabIndex=-1 이라 초점을 받는다.
          주소를 바꾸지 않고 초점만 옮기므로 링크가 아니라 버튼이다. */}
      <button className="skip-link" type="button" onClick={skipToMain}>
        본문으로 건너뛰기
      </button>
      <div className="site-header__inner">
        <a className="site-logo" href="/" ref={logoRef} aria-label="DEVICA" translate="no">
          {LOGO_LETTERS.map((letter, index) => (
            // biome-ignore lint/suspicious/noArrayIndexKey: 글자는 고정이고 순서가 바뀌지 않는다.
            <span className="site-logo__letter" aria-hidden="true" key={index}>
              {letter}
            </span>
          ))}
        </a>
        <button
          className="site-menu-button"
          ref={menuButton}
          type="button"
          aria-label={menuOpen ? '메뉴 닫기' : '메뉴 열기'}
          aria-expanded={menuOpen}
          aria-controls="site-nav"
          onClick={toggleMenu}
        >
          {menuOpen ? <CloseIcon size={24} /> : <MenuIcon />}
        </button>
        {/* 누르면 앱 안에서 화면을 옮긴다. 새 탭으로 열 때를 위해 href 는 실제 주소를 둔다. */}
        <nav
          className="site-nav"
          id="site-nav"
          aria-label="주요 메뉴"
          onClickCapture={(event) => {
            if (event.target instanceof Element && event.target.closest('a')) setMenuOpen(false);
          }}
        >
          <a
            className="site-nav__item"
            id="nav-guide-button"
            href="/faq"
            aria-current={guideActive ? 'page' : undefined}
            onClick={(event) => navigateInside(event, onGuide)}
          >
            자주 묻는 질문
          </a>
          <ServiceEntryLink
            className="site-nav__item"
            id="nav-board-button"
            href={boardHref}
            destination="board"
            entryPoint="header"
            measure={!boardActive}
            aria-current={boardActive ? 'page' : undefined}
            onNavigate={onBoard}
          >
            질문 게시판
          </ServiceEntryLink>
          <a
            className="site-nav__item"
            id="nav-product-list-button"
            href="/products"
            aria-current={productListActive ? 'page' : undefined}
            onClick={(event) => navigateInside(event, onProductList)}
          >
            제품 목록
          </a>
          <div className="site-menu-start">
            <b>내게 맞는 사양 알아보기</b>
            <span>약 2분 · 로그인 없이 시작</span>
            <a
              className="button button--primary button--wide"
              href={PATHS.category}
              onClick={(event) => navigateInside(event, () => go(PATHS.category))}
            >
              제품 추천 시작하기 <span aria-hidden="true">→</span>
            </a>
          </div>
        </nav>
      </div>
    </header>
  );
}
