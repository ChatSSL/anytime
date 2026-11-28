/**
 * 링크 복사. 브라우저는 https가 아닌 주소(지금 서버는 http)에서 navigator.clipboard를 막아서,
 * 그때는 숨긴 입력창을 만들어 복사하는 예전 방식(execCommand)으로 대신한다.
 * 성공하면 true.
 */
export async function copyText(text: string): Promise<boolean> {
  try {
    if (window.isSecureContext && navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // 아래 방식으로 다시 시도
  }
  try {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.setAttribute('readonly', '');
    ta.style.position = 'fixed';
    ta.style.top = '0';
    ta.style.left = '0';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.focus();
    ta.select();
    ta.setSelectionRange(0, text.length); // iOS
    const ok = document.execCommand('copy');
    document.body.removeChild(ta);
    return ok;
  } catch {
    return false;
  }
}

/** 모임 상세 화면 링크 (HashRouter라 #/rooms/{id}) */
export const roomLink = (roomId: string) => `${location.origin}${location.pathname}#/rooms/${roomId}`;
