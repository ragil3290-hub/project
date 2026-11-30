export type ItemCategory = 'Servis' | 'Penjualan Part';

export type PaymentStatus = 'Lunas' | 'DP' | 'Belum Lunas';

export interface StoreProfile {
  name: string;
  address: string;
  whatsapp: string;
  warrantyNote: string;
  logoDataUrl?: string;
}

export interface LineItem {
  id: string;
  name: string;
  category: ItemCategory;
  qty: number;
  unitPrice: number;
}

export interface DeviceDetails {
  deviceType: string;
  serialNumber: string;
  complaint: string;
  accessories: string;
}

export interface ReceiptRecord {
  id: string;
  invoiceNumber: string;
  date: string; // YYYY-MM-DD
  customerName: string;
  customerPhone: string;
  device: DeviceDetails;
  items: LineItem[];
  amountPaid: number;
  paymentStatus: PaymentStatus;
  notes: string;
  createdAt: string;
  updatedAt: string;
  storeSnapshot?: StoreProfile;
}

export interface ReceiptTotals {
  subtotal: number;
  amountPaid: number;
  remainingDue: number;
  changeDue: number;
}
