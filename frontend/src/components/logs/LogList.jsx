import { Table } from "react-bootstrap";
import LogItem from "./LogItem";

export default function LogList(props) {
  if (!props.logs || props.logs.length === 0) {
    //can't call map; retunr
    return <p>No logs found</p>;
  }

  return (
    <Table striped hover responsive>
      <thead>
        <tr>
            <th>Id</th>
            <th>Category</th>
            <th>Description</th>
            <th>Created At</th>
            <th>Modified At</th>
        </tr>
      </thead>
      <tbody>
        {props.logs.map((log) => (
          <LogItem key={log.id} {...log} />
        ))}
      </tbody>
    </Table>
  );
}
