package palamarchuk.sitelistgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

public class SiteListGenerator {
    private static final String SCRAPED = "scraped";
    private static final String VISITED = "visited";
    private static final String CENTER = "center";
    private static final String HELP = "help";
    private static final String SITE_LIST = "site-list";
    private static final String DISTANCE = "distance";
    private static final String TITLE = "title";

    private final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        new SiteListGenerator().run(args);
    }
    private void run(String[] args) throws Exception {
        var optionsOpt = parseOptions(args);
        if (optionsOpt.isEmpty()) {
            return;
        }
        var options = optionsOpt.get();

        var places = loadPlaces(options);

        if (options.centerLat.isPresent()) {
            print("Sorting places by distance");
            addDistanceAndSort(places, options.centerLat.get(), options.centerLng.get());
        }
        generateSiteList(places, options);
    }

    private void generateSiteList(List<JsonNode> places, SLGOptions options) throws IOException {
        var useDistance = options.centerLat.isPresent();
        try (Writer out = options.siteList) {
            out.write("<!DOCTYPE html>\n<html>\n");
            out.write("<header>\n<title>Visit</title>\n</header>\n");
            out.write("<body>\n<table border=\"1px\">\n");
            out.write("<tr><th>Idx</th>\n");
            if (useDistance) {
                out.write("<th>Distance</th>");
            }
            out.write("<th>Website</th><th>Map</th><th>Name</th>\n");
            out.write("</tr>\n");

            var placeIdx = 1;
            for (var place: places) {
                out.write("<tr><td>" + placeIdx++ + "</td>");
                if (useDistance) {
                    double distance = place.get(DISTANCE).asDouble();
                    out.write("<td>" + String.format("%.2f", distance) + "</td>");
                }

                var title = place.get(TITLE).asText();
                out.write("<td>");
                var website = getWebsite(place);
                URI uri;
                try {
                    uri = new URI(website);
                } catch (URISyntaxException e) {
                    // should not happen because it is already validated
                    throw new RuntimeException(e);
                }
                String host = getHost(uri);
                out.write("<a href=\"http://" + host + "\">" + host + "</a>");
                out.write("</td>");

                var mapUrl = place.get("searchPageUrl").asText();
                out.write("<td><a href=\"" + mapUrl + "\">map</a></td>");
                out.write("<td>" + title + "</td>");
                out.write("</tr>\n");
            }

            out.write("</table>\n</body>\n</html>\n");
        }
    }

    private void addDistanceAndSort(List<JsonNode> places, double centerLat, double centerLng) {
        for (var place: places) {
            ObjectNode location = (ObjectNode) place.get("location");
            if (place instanceof ObjectNode o) {
                double placeLat = location.get("lat").asDouble();
                double placeLng = location.get("lng").asDouble();
                double metersToMiles = 1609.344;
                double distance = distance(centerLat, centerLng, placeLat, placeLng) / metersToMiles;
                o.put(DISTANCE, distance);
            } else {
                throw new IllegalArgumentException("Unexpected node type " + place.getClass() +
                        " in " + place);
            }
        }

        places.sort(Comparator.comparingDouble(n -> n.get(DISTANCE).asDouble()));
    }

    private boolean hasWebsite(JsonNode place) {
        JsonNode websiteNode = place.get("website");
        return websiteNode != null && !websiteNode.isNull();
    }

    private List<JsonNode> loadPlaces(SLGOptions options) throws IOException {
        var visitedSites = loadVisitedSites(options);

        JsonNode root = mapper.readTree(options.scrapedPlaces);
        print("Loaded " + root.size() + " scraped places");
        int noWebsitePlaceCount = 0;
        var places = new ArrayList<JsonNode>();
        for (var n: root) {
            if (!hasWebsite(n)) {
                noWebsitePlaceCount++;
                continue;
            }
            var website = getWebsite(n);
            URI uri;
            try {
                uri = new URI(website);
            } catch (URISyntaxException e) {
                print("Failed to parse " + website + " for " + n.get(TITLE) + ", skipping");
                continue;
            }
            String scheme = uri.getScheme();
            if (scheme == null || !scheme.equals("https") && !scheme.equals("http")) {
                print("Unexpected scheme " + scheme + " in " + website + ", skipping it");
                continue;
            }
            String host = getHost(uri);
            if (!visitedSites.contains(host)) {
                places.add(n);
            }
        }
        print(noWebsitePlaceCount + " places don't have web sites and were excluded.");
        print("Filtered down to " + places.size() + " places");
        return places;
    }

    private static String getHost(URI uri) {
        String host = uri.getHost();
        String www = "www.";
        if (host.startsWith(www)) {
            host = host.substring(www.length());
        }
        return host;
    }

    private static String getWebsite(JsonNode place) {
        var website = place.get("website").asText();
        var urlPrefix = "/url?q=";
        if (website.startsWith(urlPrefix)) {
            website = website.substring(urlPrefix.length());
        }
        return website;
    }

    private HashSet<String> loadVisitedSites(SLGOptions options) throws IOException {
        JsonNode root = mapper.readTree(options.visitedSites);
        var visitedSites = new HashSet<String>();
        root.fieldNames().forEachRemaining(visitedSites::add);
        print("Loaded " + visitedSites.size() + " visited web sites");
        return visitedSites;
    }

    private Optional<SLGOptions> parseOptions(String[] args) throws IOException {
        var options = createOptions();
        try {
            CommandLine cl = ((CommandLineParser) new DefaultParser()).parse(options, args);
            if (cl.hasOption(HELP)) {
                printHelp(options);
                return Optional.empty();
            }

            var o = new SLGOptions();
            if (cl.hasOption(SCRAPED)) {
                String fileName = cl.getOptionValue(SCRAPED);
                o.scrapedPlaces = new FileReader(fileName);
                print("Loading Google Map scraping results from " + fileName);
            } else {
                printError("The parameter \"" + SCRAPED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(VISITED)) {
                String fileName = cl.getOptionValue(VISITED);
                o.visitedSites = new FileReader(fileName);
                print("Loading visited web sites from " + fileName);
            } else {
                printError("The parameter \"" + VISITED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(SITE_LIST)) {
                String fileName = cl.getOptionValue(SITE_LIST);
                o.siteList = new FileWriter(fileName);
                print("Writing sites to visit to " + fileName);
            } else {
                printError("The parameter \"" + SITE_LIST + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(CENTER)) {
                var s = cl.getOptionValue(CENTER);
                var parts = s.split(",");
                if (parts.length != 2) {
                    printError("Expected 2 components in the \"" + CENTER + "\" value, but got "
                            + parts.length, options);
                    return Optional.empty();
                }
                o.centerLat = Optional.of(Double.parseDouble(parts[0]));
                o.centerLng = Optional.of(Double.parseDouble(parts[1]));
            }

            return Optional.of(o);
        } catch (ParseException e) {
            print("Command line parsing failure: " + e.getMessage());
            return Optional.empty();
        }
    }

    private static Options createOptions() {
        var options = new Options();
        options.addOption("s", SCRAPED, true, "JSON file name with the output of the APIFY Google "
                + "Maps Scraper. Required.");
        options.addOption("v", VISITED, true,"JSON file name with the output of the VisitLogger "
                + "browser extension with a list of already visited sites. Required. The already "
                + "visited sites in the Scraper output will be skipped.");
        options.addOption("c", CENTER, true, "If specified the place entries in the output HTML "
                + "file will be ordered by a distance to the specified coordinates. Optional. "
                + "The value is two floating point numbers showing the center latitude and "
                + "longitude, for example \"38.91753068230539,-77.0379479525436\".");
        options.addOption("l", SITE_LIST, true, "The name of the HTML file to generate with the "
                + "list of web sites to visit. Required.");
        options.addOption("h", HELP, false, "Print this message and exit. Optional.");
        return options;
    }

    private void printError(String message, Options options) {
        print("ERROR: " + message);
        print("");
        printHelp(options);
    }

    private void print(String s) {
        System.out.println(s);
    }

    private void printHelp(Options options) {
        HelpFormatter formatter = new HelpFormatter();
        formatter.setWidth(100);

        String header = "generates an HTML list of company websites to visit, filtered by "
            + "already-visited sites and optionally sorted by distance from a specified location.";
        formatter.printHelp("gmSearch", header, options, null);
    }

    /**
     * Calculate distance between two points in latitude and longitude taking
     * into account height difference. If you are not interested in height
     * difference pass 0.0. Uses Haversine method as its base.
     * @return distance in meters.
     */
    public static double distance(double lat1, double lng1, double lat2, double lng2) {
        int R = 6371; // Radius of the earth

        double latDistance = Math.toRadians(lat2 - lat1);
        double lonDistance = Math.toRadians(lng2 - lng1);
        double a = Math.sin(latDistance / 2) * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2) * Math.sin(lonDistance / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c * 1000; // convert to meters
    }

    private static class SLGOptions {
        Reader scrapedPlaces;
        Reader visitedSites;
        Writer siteList;
        Optional<Double> centerLat = Optional.empty();
        Optional<Double> centerLng = Optional.empty();
    }
}