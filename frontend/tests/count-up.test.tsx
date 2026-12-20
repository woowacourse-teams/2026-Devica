import { act, cleanup, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { CountUp } from '../src/LandingMotion';

// NumberFlow 는 jsdom 에서 그리지 않는다. 받은 값과 애니메이션 여부만 글자로 남긴다.
vi.mock('@number-flow/react', () => ({
  default: ({ value, animated }: { value: number; animated?: boolean }) => (
    <span data-testid="flow">{`${value}${animated === false ? ' (즉시)' : ''}`}</span>
  ),
}));

let intersect: (isIntersecting: boolean) => void = () => {};

beforeEach(() => {
  vi.useFakeTimers();
  vi.stubGlobal('matchMedia', () => ({ matches: false, addEventListener: vi.fn(), removeEventListener: vi.fn() }));
  vi.stubGlobal(
    'IntersectionObserver',
    class {
      constructor(callback: (entries: { isIntersecting: boolean }[]) => void) {
        intersect = (isIntersecting) => callback([{ isIntersecting }]);
      }
      observe() {}
      disconnect() {}
    },
  );
});

afterEach(() => {
  cleanup();
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

async function setReveal(element: HTMLElement, state: string) {
  await act(async () => {
    element.dataset.landingReveal = state;
  });
}

test('등장 요소 안의 숫자는 요소가 보일 때 지연 뒤 올라가고, 처음 상태로 돌아가면 애니메이션 없이 되돌아간다', async () => {
  const { container } = render(
    <figure data-landing-reveal="pending">
      <CountUp to={85} delay={650} />
    </figure>,
  );
  const figure = container.querySelector('figure') as HTMLElement;
  // 처음 상태(pending)라 시작값을 애니메이션 없이 그린다.
  expect(screen.getByTestId('flow').textContent).toBe('0 (즉시)');

  await setReveal(figure, 'visible');
  await act(async () => {
    vi.advanceTimersByTime(649);
  });
  expect(screen.getByTestId('flow').textContent).toBe('0 (즉시)');
  await act(async () => {
    vi.advanceTimersByTime(1);
  });
  expect(screen.getByTestId('flow').textContent).toBe('85');

  // 화면을 벗어나면 막대처럼 처음으로 돌아가고, 다시 들어오면 다시 올라간다.
  await setReveal(figure, 'pending');
  expect(screen.getByTestId('flow').textContent).toBe('0 (즉시)');
  await setReveal(figure, 'visible');
  await act(async () => {
    vi.advanceTimersByTime(650);
  });
  expect(screen.getByTestId('flow').textContent).toBe('85');
});

test('올라가기 전에 요소가 처음 상태로 돌아가면 예약한 상승을 취소한다', async () => {
  const { container } = render(
    <figure data-landing-reveal="pending">
      <CountUp to={85} delay={650} />
    </figure>,
  );
  const figure = container.querySelector('figure') as HTMLElement;

  await setReveal(figure, 'visible');
  await setReveal(figure, 'pending');
  await act(async () => {
    vi.advanceTimersByTime(1000);
  });
  expect(screen.getByTestId('flow').textContent).toBe('0 (즉시)');
});

test('등장 요소 밖의 숫자는 화면에 들어올 때 한 번만 올라간다', async () => {
  render(<CountUp to={20} />);
  expect(screen.getByTestId('flow').textContent).toBe('0');

  await act(async () => {
    intersect(true);
    vi.advanceTimersByTime(0);
  });
  expect(screen.getByTestId('flow').textContent).toBe('20');
});
