// jest-dom adds custom jest matchers for asserting on DOM nodes.
// allows you to do things like:
// expect(element).toHaveTextContent(/react/i)
// learn more: https://github.com/testing-library/jest-dom
import '@testing-library/jest-dom';
import { TextEncoder, TextDecoder } from 'util';

// React Router 7 needs TextEncoder/TextDecoder, which the test browser (jsdom) in Jest 27 lacks
global.TextEncoder = TextEncoder;
global.TextDecoder = TextDecoder;
