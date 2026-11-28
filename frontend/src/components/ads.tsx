import { useApp } from '../store';

/**
 * 인터넷 광고 자리 (PC 화면 전용, 1280px 이상에서만 보인다).
 * - rail:    왼쪽 메뉴와 가운데 화면 사이 (모든 탭 화면)
 * - between: 홈의 가운데 열과 오른쪽 열 사이
 * 지금은 자리만 잡아 두었다. 실제 광고(예: Google AdSense) 코드는 추후 이 컴포넌트 안에 넣는다.
 * 무료 사용자에게는 보이고, 유료 구독(프리미엄) 사용자에게는 아예 보이지 않게 할 예정이다.
 * (지금은 설정의 광고 표시 끄기·프리미엄 미리보기로 시연)
 */
export function AdSlot({ place }: { place: 'rail' | 'between' }) {
  const { s } = useApp();
  if (!s.settings.ads || s.settings.premium) return null;
  return (
    <aside className={`adslot ${place === 'rail' ? 'adrail' : 'adbetween'}`} aria-label="광고 영역">
      <b>광고</b>
      <span>추후 인터넷 광고가<br />들어올 자리예요</span>
      <span className="num">160 × 600</span>
      <span className="cap">프리미엄 구독 시<br />보이지 않아요 (예정)</span>
    </aside>
  );
}
