export default function LogItem(props) {
  return (
    <tr>
      <td>{props.id}</td>
      <td>{props.category}</td>
      <td>{props.description}</td>
      <td>{props.createdAt}</td>
      <td>{props.modifiedAt}</td>
    </tr>
  );
}
