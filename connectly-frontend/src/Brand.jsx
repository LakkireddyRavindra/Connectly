export function Brand() {
  return (
    <span className="brand">
      <svg aria-hidden="true" viewBox="0 0 40 40" width="36" height="36">
        <path d="M5 25a15 15 0 1 1 10 10L4 38l3-9" fill="currentColor" />
        <path
          d="M13 19q7 11 15 0"
          stroke="var(--brand-smile,#5a49e8)"
          strokeWidth="3.5"
          strokeLinecap="round"
          fill="none"
        />
      </svg>
      Connectly
    </span>
  );
}

export function Art() {
  return (
    <svg className="art" aria-hidden="true" viewBox="0 0 500 320" fill="none">
      <ellipse
        cx="250"
        cy="165"
        rx="221"
        ry="96"
        transform="rotate(-20 250 165)"
        stroke="currentColor"
        strokeOpacity=".35"
        strokeDasharray="6 7"
        strokeWidth="2"
      />
      <g transform="translate(67 78) rotate(-12 110 76)">
        <path
          fill="#302585"
          opacity=".25"
          d="M40 14h140a40 40 0 0 1 40 40v74a40 40 0 0 1-40 40h-90l-58 34 10-34a40 40 0 0 1-40-40V54A40 40 0 0 1 40 14"
        />
        <path
          fill="#c7baff"
          d="M40 0h140a40 40 0 0 1 40 40v74a40 40 0 0 1-40 40h-90l-58 34 10-34a40 40 0 0 1-42-40V40A40 40 0 0 1 40 0"
        />
        <path
          d="M75 62v14m55-14v14M84 99q18 19 39 0"
          stroke="#2a215b"
          strokeWidth="10"
          strokeLinecap="round"
        />
      </g>
      <g transform="translate(244 123) rotate(11 97 76)">
        <path
          fill="#ffb698"
          d="M40 0h112a40 40 0 0 1 40 40v61a40 40 0 0 1-40 40l11 32-54-32H40a40 40 0 0 1-40-40V40A40 40 0 0 1 40 0"
        />
        <path
          d="M59 65q9-14 18 0m40 0q9-14 18 0M81 89q16 18 33 0"
          stroke="#382254"
          strokeWidth="9"
          strokeLinecap="round"
        />
      </g>
      <path
        d="M323 21q4 32 36 36-32 4-36 36-4-32-36-36 32-4 36-36M68 213q2 19 22 21-20 3-22 22-3-19-22-22 19-2 22-21"
        fill="#ffe492"
      />
      <path
        d="M394 89l17-26m-4 42 30-10M95 58 76 36"
        stroke="currentColor"
        strokeWidth="6"
        strokeLinecap="round"
      />
      <circle cx="200" cy="281" r="8" fill="#8bedd6" />
    </svg>
  );
}
