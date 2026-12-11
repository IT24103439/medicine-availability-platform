import art from '../../shared/ui/illustration.module.css';

/** A shelf with a dashed empty slot, for searches with no match. Decorative. */
export function EmptyShelfIllustration() {
  return (
    <svg className={art.illustration} viewBox="0 0 320 220" aria-hidden="true" focusable="false">
      <rect className={art.paper} x="20" y="16" width="232" height="190" />
      <line className={art.line} x1="20" y1="78" x2="252" y2="78" />
      <line className={art.line} x1="20" y1="142" x2="252" y2="142" />
      <rect className={art.tint} x="36" y="42" width="30" height="36" />
      <rect className={art.paper} x="74" y="52" width="24" height="26" />
      <rect className={art.brandLine} x="106" y="46" width="28" height="32" />
      <rect className={art.dashed} x="40" y="98" width="88" height="40" />
      <rect className={art.tint} x="150" y="104" width="38" height="38" />
      <rect className={art.paper} x="196" y="112" width="40" height="30" />
      <rect className={art.paper} x="36" y="164" width="44" height="42" />
      <rect className={art.tint} x="88" y="172" width="30" height="34" />
      <rect className={art.paper} x="166" y="168" width="34" height="38" />
      {/* Magnifier */}
      <circle className={art.paper} cx="236" cy="96" r="38" />
      <circle className={art.tint} cx="236" cy="96" r="28" />
      <line className={`${art.line} ${art.thick}`} x1="263" y1="123" x2="298" y2="158" />
    </svg>
  );
}
