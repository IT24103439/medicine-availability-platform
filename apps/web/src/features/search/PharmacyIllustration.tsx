import art from '../../shared/ui/illustration.module.css';

/** A pharmacy front with a cross sign and stocked shelves in the window. Decorative. */
export function PharmacyIllustration() {
  return (
    <svg className={art.illustration} viewBox="0 0 480 300" aria-hidden="true" focusable="false">
      <line className={art.line} x1="16" y1="282" x2="464" y2="282" />
      <rect className={art.paper} x="56" y="44" width="368" height="238" />
      <rect className={art.brandLine} x="46" y="32" width="388" height="18" />
      {/* Name board */}
      <rect className={art.tint} x="84" y="68" width="216" height="38" />
      <line className={art.line} x1="102" y1="82" x2="228" y2="82" />
      <line className={art.muted} x1="102" y1="93" x2="196" y2="93" />
      {/* Cross sign */}
      <rect className={art.brandLine} x="330" y="60" width="62" height="62" />
      <rect className={art.onBrand} x="354" y="70" width="14" height="42" />
      <rect className={art.onBrand} x="340" y="84" width="42" height="14" />
      {/* Window with shelves */}
      <rect className={art.tint} x="84" y="126" width="216" height="130" />
      <line className={art.line} x1="84" y1="170" x2="300" y2="170" />
      <line className={art.line} x1="84" y1="214" x2="300" y2="214" />
      <rect className={art.paper} x="98" y="140" width="24" height="30" />
      <rect className={art.paper} x="128" y="148" width="20" height="22" />
      <path className={art.paper} d="M162 170v-20a6 6 0 0 1 6-6h0v-6h8v6a6 6 0 0 1 6 6v20z" />
      <rect className={art.brandLine} x="196" y="144" width="26" height="26" />
      <rect className={art.paper} x="230" y="152" width="18" height="18" />
      <rect className={art.paper} x="254" y="138" width="30" height="32" />
      <rect className={art.paper} x="98" y="190" width="34" height="24" />
      <path className={art.paper} d="M146 214v-24a7 7 0 0 1 7-7v-7h10v7a7 7 0 0 1 7 7v24z" />
      <rect className={art.paper} x="184" y="186" width="22" height="28" />
      <rect className={art.paper} x="212" y="196" width="40" height="18" />
      <rect className={art.brandLine} x="258" y="192" width="22" height="22" />
      <rect className={art.paper} x="98" y="230" width="52" height="26" />
      <rect className={art.paper} x="160" y="236" width="28" height="20" />
      <rect className={art.paper} x="236" y="232" width="48" height="24" />
      {/* Door */}
      <rect className={art.paper} x="322" y="140" width="80" height="142" />
      <rect className={art.tint} x="334" y="154" width="56" height="62" />
      <circle className={art.line} cx="390" cy="234" r="3" />
      <line className={art.line} x1="322" y1="268" x2="402" y2="268" />
    </svg>
  );
}
