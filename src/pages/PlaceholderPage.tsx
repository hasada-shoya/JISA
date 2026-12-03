type PlaceholderPageProps = {
  screenId: string;
  title: string;
  traces: string[];
  todo: string;
};

export function PlaceholderPage(props: PlaceholderPageProps): JSX.Element {
  const { screenId, title, traces, todo } = props;

  return (
    <section className="placeholder">
      <h2>
        {screenId}: {title}
      </h2>
      <p>
        TODO トレース: {traces.join(" / ")}
      </p>
      <ul>
        <li>{todo}</li>
      </ul>
    </section>
  );
}
