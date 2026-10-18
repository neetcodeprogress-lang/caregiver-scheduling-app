import { useState } from 'react';
import { Button, Form, Modal } from 'react-bootstrap';
import { keycloak } from "../../keycloak";
import { API_URL } from "../../config";

const CareLogModal = ({ show, handleClose, onSuccess }) => {
    //Default the category to OTHER
  const [formData, setFormData] = useState({ category: 'OTHER', description: '' });

  const handleSave = async () => {
    try {
      const response = await fetch(`${API_URL}/api/carelog`, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${keycloak.token}`
        },
        body: JSON.stringify(formData),
      });

      if (response.ok) {
        setFormData({ category: '', description: '' }); // Clear form
        onSuccess(); // Refresh the list in parent
        handleClose(); // Close modal
      }
    } catch (error) {
      console.error("Save failed:", error);
    }
  };

  return (
    <Modal show={show} onHide={handleClose} centered>
      <Modal.Header closeButton>
        <Modal.Title>New Care Log</Modal.Title>
      </Modal.Header>
      <Modal.Body>
        <Form>
          <Form.Group className="mb-3">
            <Form.Label>Category</Form.Label>
            <Form.Select
                value={formData.category}
                onChange={(e) => setFormData({...formData, category: e.target.value})}
                >
                    <option value="MEDICATION">Medication</option>
                    <option value="FOOD">Food</option>
                    <option value="HYDRATION">Hydration</option>
                    <option value="SLEEP">Sleep</option>
                    <option value="RESTROOM">Restroom</option>
                    <option value="OTHER">Other</option>
            </Form.Select>
          </Form.Group>
          <Form.Group className="mb-3">
            <Form.Label>Description</Form.Label>
            <Form.Control 
              as="textarea" 
              rows={3} 
              value={formData.description}
              onChange={(e) => setFormData({...formData, description: e.target.value})}
            />
          </Form.Group>
        </Form>
      </Modal.Body>
      <Modal.Footer>
        <Button variant="secondary" onClick={handleClose}>Cancel</Button>
        <Button variant="primary" onClick={handleSave}>Save</Button>
      </Modal.Footer>
    </Modal>
  );
};

export default CareLogModal;