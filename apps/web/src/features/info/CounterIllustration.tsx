import art from '../../shared/ui/illustration.module.css';

/**
 * A pharmacy counter with a phone showing three status rows: available, not available and
 * unknown, drawn with the same marks the site uses. Decorative.
 */
export function CounterIllustration() {
  return (
    <svg className={art.illustration} viewBox="0 0 480 320" aria-hidden="true" focusable="false">
      {/* Shelves behind the counter */}
      <rect className={art.tint} x="28" y="24" width="300" height="160" />
      <line className={art.line} x1="28" y1="78" x2="328" y2="78" />
      <line className={art.line} x1="28" y1="132" x2="328" y2="132" />
      <rect className={art.paper} x="44" y="44" width="28" height="34" />
      <rect className={art.brandLine} x="80" y="52" width="24" height="26" />
      <rect className={art.paper} x="112" y="40" width="40" height="38" />
      <rect className={art.paper} x="196" y="50" width="30" height="28" />
      <rect className={art.paper} x="234" y="44" width="22" height="34" />
      <rect className={art.paper} x="44" y="100" width="46" height="32" />
      <rect className={art.paper} x="100" y="106" width="26" height="26" />
      <rect className={art.brandLine} x="174" y="98" width="34" height="34" />
      <rect className={art.paper} x="216" y="108" width="40" height="24" />
      <rect className={art.paper} x="274" y="100" width="34" height="32" />
      {/* Counter */}
      <rect className={art.brandLine} x="16" y="196" width="448" height="14" />
      <rect className={art.paper} x="28" y="210" width="424" height="94" />
      <line className={art.muted} x1="28" y1="254" x2="452" y2="254" />
      {/* Phone in front */}
      <rect className={art.paper} x="318" y="62" width="128" height="242" rx="14" />
      <rect className={art.tint} x="330" y="84" width="104" height="196" rx="4" />
      <line className={art.line} x1="370" y1="72" x2="394" y2="72" />
      <rect className={art.available} x="342" y="106" width="16" height="16" />
      <line className={art.line} x1="368" y1="110" x2="420" y2="110" />
      <line className={art.muted} x1="368" y1="120" x2="404" y2="120" />
      <rect className={art.line} x="343" y="149" width="14" height="14" />
      <line className={art.line} x1="343" y1="163" x2="357" y2="149" />
      <line className={art.line} x1="368" y1="152" x2="420" y2="152" />
      <line className={art.muted} x1="368" y1="162" x2="398" y2="162" />
      <rect className={`${art.dashed} ${art.fineDash}`} x="343" y="191" width="14" height="14" />
      <line className={art.line} x1="368" y1="194" x2="420" y2="194" />
      <line className={art.muted} x1="368" y1="204" x2="410" y2="204" />
      <rect className={art.brandLine} x="342" y="236" width="80" height="28" rx="2" />
    </svg>
  );
}
