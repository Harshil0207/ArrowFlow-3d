export function Floaters() {
  return (
    <div className="floaters" aria-hidden="true">
      {["blue", "gold"].map((tone, i) => (
        <svg key={tone} className={"piece " + tone} viewBox="0 0 160 140">
          <defs>
            <linearGradient id={tone} x2=".4" y2="1">
              <stop stopColor={i ? "#fff292" : "#79caff"} />
              <stop offset=".52" stopColor={i ? "#ffd337" : "#3884ff"} />
              <stop offset="1" stopColor={i ? "#ffac0b" : "#1c50ed"} />
            </linearGradient>
            <path
              id={"elbow" + i}
              d="M20 92H48Q55 92 55 85V60Q55 32 83 32H101V17Q101 8 110 14L150 43Q156 48 150 53L110 82Q101 89 101 79V64H93Q87 64 87 70V96Q87 124 59 124H20Q6 124 6 108Q6 92 20 92Z"
            />
          </defs>
          {[12, 9, 6, 3, 0].map((y) => (
            <use
              key={y}
              href={"#elbow" + i}
              transform={"translate(0 " + y + ")"}
              fill={y ? (i ? "#e88809" : "#1635bf") : "url(#" + tone + ")"}
              stroke={y ? "none" : "#ffffff65"}
              strokeWidth="2"
            />
          ))}
        </svg>
      ))}
      <i className="sphere" />
      <i className="sphere tiny" />
      <i className="plus">+</i>
    </div>
  );
}
export function Diagram({ i }) {
  const paths = [
    "M14 65H38V22H74V44H120",
    "M14 28H42V60H78",
    "M14 64H45V23H105V60H130",
  ];
  return (
    <svg className="diagram" viewBox="0 0 150 85" aria-hidden="true">
      <defs>
        <marker
          id={"tip" + i}
          markerWidth="4"
          markerHeight="4"
          refX="2"
          refY="2"
          orient="auto"
        >
          <path d="M0 0L4 2L0 4Z" fill="currentColor" />
        </marker>
      </defs>
      {i === 1 && (
        <path
          d="M95 72V25H127"
          fill="none"
          stroke="#ff6473"
          strokeWidth="6"
          strokeLinejoin="round"
        />
      )}
      <path
        d={paths[i]}
        fill="none"
        stroke="currentColor"
        strokeWidth="6"
        strokeLinecap="round"
        strokeLinejoin="round"
        markerEnd={"url(#tip" + i + ")"}
      />
      <path
        className="spark"
        d={paths[i]}
        fill="none"
        stroke="white"
        strokeDasharray="12 230"
        strokeWidth="3"
        strokeLinecap="round"
      />
    </svg>
  );
}
