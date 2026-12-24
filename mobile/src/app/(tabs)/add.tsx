import { Redirect } from 'expo-router';

/** Only gives the button of the bar its place: the form is above the tabs, without them. */
export default function Add() {
  return <Redirect href="/new-purchase" />;
}
